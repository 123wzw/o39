class BimManager {
    constructor(viewer) {
        this.viewer = viewer;
        this.bimModels = new Map();
        this.bimPrimitives = new Map();
    }

    async loadBimModel(modelData) {
        try {
            const lon = modelData.centerLongitude;
            const lat = modelData.centerLatitude;
            const height = modelData.centerHeight || 0;

            if (lon === undefined || lon === null || lat === undefined || lat === null) {
                console.error('BIM模型缺少定位坐标:', modelData.modelName);
                return null;
            }

            this.validateWgs84(lon, lat, modelData.modelName);

            const modelUri = this.resolveModelUri(modelData);

            if (modelData.fileFormat === 'GLTF' || modelData.fileFormat === 'GLB') {
                return await this.loadGltfModel(modelData, modelUri, lon, lat, height);
            }

            console.warn(`不支持的BIM格式: ${modelData.fileFormat}`);
            return null;

        } catch (error) {
            console.error('BIM模型加载失败:', error);
            throw error;
        }
    }

    async loadGltfModel(modelData, modelUri, lon, lat, height) {
        const origin = Cesium.Cartesian3.fromDegrees(lon, lat, height);

        const heading = Cesium.Math.toRadians(modelData.rotationZ || 0);
        const pitch = Cesium.Math.toRadians(modelData.rotationX || 0);
        const roll = Cesium.Math.toRadians(modelData.rotationY || 0);
        const scale = modelData.scale || 1.0;

        const hpr = new Cesium.HeadingPitchRoll(heading, pitch, roll);

        const enuToFixed = Cesium.Transforms.eastNorthUpToFixedFrame(origin);
        const headingRotation = Cesium.Matrix4.fromRotationTranslation(
            Cesium.Matrix3.fromHeadingPitchRoll(hpr)
        );

        const modelMatrix = Cesium.Matrix4.multiply(
            enuToFixed,
            headingRotation,
            new Cesium.Matrix4()
        );

        if (scale !== 1.0) {
            const scaleMatrix = Cesium.Matrix4.fromScale(new Cesium.Cartesian3(scale, scale, scale));
            Cesium.Matrix4.multiply(modelMatrix, scaleMatrix, modelMatrix);
        }

        try {
            const model = await Cesium.Model.fromGltfAsync({
                url: modelUri,
                modelMatrix: modelMatrix,
                minimumPixelSize: 64,
                maximumScale: 20000,
                allowPicking: true,
                clampAnimations: true,
                scene: this.viewer.scene
            });

            model.id = `bim_${modelData.id}`;
            model._pipe3dData = modelData;

            this.bimModels.set(modelData.id, model);
            this.bimPrimitives.set(modelData.id, model);

            this.viewer.scene.primitives.add(model);

            this.viewer.flyTo({
                destination: Cesium.Cartesian3.fromDegrees(lon, lat, height + 100),
                orientation: {
                    heading: Cesium.Math.toRadians(0),
                    pitch: Cesium.Math.toRadians(-45),
                    roll: 0
                },
                duration: 1.5
            });

            console.log(`BIM模型加载成功: ${modelData.modelName}, 定位: (${lon}, ${lat}, ${height})`);
            return model;

        } catch (gltfError) {
            console.warn('Model.fromGltf失败, 降级使用Entity API:', gltfError.message);
            return await this.loadGltfAsEntity(modelData, modelUri, origin, hpr, scale);
        }
    }

    async loadGltfAsEntity(modelData, modelUri, origin, hpr, scale) {
        const orientation = Cesium.Transforms.headingPitchRollQuaternion(origin, hpr);

        const entity = this.viewer.entities.add({
            id: `bim_${modelData.id}`,
            name: modelData.modelName,
            position: origin,
            orientation: orientation,
            model: {
                uri: modelUri,
                scale: scale,
                minimumPixelSize: 64,
                maximumScale: 20000
            },
            properties: {
                type: 'bim',
                data: modelData
            }
        });

        this.bimModels.set(modelData.id, entity);

        console.log(`BIM模型(Entity模式)加载成功: ${modelData.modelName}`);
        return entity;
    }

    updateModelTransform(modelId, transform) {
        const model = this.bimModels.get(modelId);
        if (!model) return;

        const modelData = model._pipe3dData || model.properties?.data?.getValue();

        const lon = transform.centerLongitude !== undefined ? transform.centerLongitude : modelData.centerLongitude;
        const lat = transform.centerLatitude !== undefined ? transform.centerLatitude : modelData.centerLatitude;
        const height = transform.centerHeight !== undefined ? transform.centerHeight : (modelData.centerHeight || 0);

        const heading = Cesium.Math.toRadians(transform.rotationZ !== undefined ? transform.rotationZ : (modelData.rotationZ || 0));
        const pitch = Cesium.Math.toRadians(transform.rotationX !== undefined ? transform.rotationX : (modelData.rotationX || 0));
        const roll = Cesium.Math.toRadians(transform.rotationY !== undefined ? transform.rotationY : (modelData.rotationY || 0));
        const scale = transform.scale !== undefined ? transform.scale : (modelData.scale || 1.0);

        const origin = Cesium.Cartesian3.fromDegrees(lon, lat, height);
        const hpr = new Cesium.HeadingPitchRoll(heading, pitch, roll);

        if (model instanceof Cesium.Model) {
            const enuToFixed = Cesium.Transforms.eastNorthUpToFixedFrame(origin);
            const headingRotation = Cesium.Matrix4.fromRotationTranslation(
                Cesium.Matrix3.fromHeadingPitchRoll(hpr)
            );
            const modelMatrix = Cesium.Matrix4.multiply(enuToFixed, headingRotation, new Cesium.Matrix4());

            if (scale !== 1.0) {
                const scaleMatrix = Cesium.Matrix4.fromScale(new Cesium.Cartesian3(scale, scale, scale));
                Cesium.Matrix4.multiply(modelMatrix, scaleMatrix, modelMatrix);
            }

            model.modelMatrix = modelMatrix;
        } else {
            model.position = origin;
            model.orientation = Cesium.Transforms.headingPitchRollQuaternion(origin, hpr);
            if (model.model) {
                model.model.scale = scale;
            }
        }
    }

    removeBimModel(modelId) {
        const model = this.bimModels.get(modelId);
        if (!model) return;

        if (model instanceof Cesium.Model) {
            this.viewer.scene.primitives.remove(model);
        } else {
            this.viewer.entities.remove(model);
        }

        this.bimModels.delete(modelId);
        this.bimPrimitives.delete(modelId);
    }

    async loadAllBimModels() {
        try {
            const models = await API.bim.getAll();
            const results = [];

            for (const modelData of models) {
                try {
                    const entity = await this.loadBimModel(modelData);
                    if (entity) results.push(entity);
                } catch (e) {
                    console.warn(`跳过模型 ${modelData.modelName}:`, e);
                }
            }

            return results;
        } catch (error) {
            console.error('加载BIM模型列表失败:', error);
            return [];
        }
    }

    toggleBimLayer(visible) {
        this.bimModels.forEach(model => {
            if (model instanceof Cesium.Model) {
                model.show = visible;
            } else {
                model.show = visible;
            }
        });
    }

    clearAll() {
        this.bimModels.forEach((model, id) => {
            if (model instanceof Cesium.Model) {
                this.viewer.scene.primitives.remove(model);
            } else {
                this.viewer.entities.remove(model);
            }
        });
        this.bimModels.clear();
        this.bimPrimitives.clear();
    }

    getModelEntity(modelId) {
        return this.bimModels.get(modelId);
    }

    getAllModels() {
        return Array.from(this.bimModels.values());
    }

    resolveModelUri(modelData) {
        let uri = modelData.filePath;
        if (!uri) return uri;

        if (!uri.startsWith('http') && !uri.startsWith('/')) {
            uri = `${Config.API_BASE_URL}/bim/${modelData.id}/download`;
        }

        return uri;
    }

    validateWgs84(lon, lat, modelName) {
        if (lon < -180 || lon > 180 || lat < -90 || lat > 90) {
            console.error(`BIM模型[${modelName}]坐标超出WGS84范围: lon=${lon}, lat=${lat}`);
        }

        if (Math.abs(lon) <= 90 && Math.abs(lat) > 90) {
            console.warn(`BIM模型[${modelName}]疑似经纬度颠倒: lon=${lon}, lat=${lat}，应交换`);
        }
    }
}
