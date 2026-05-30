class PipeRenderer {
    constructor(viewer) {
        this.viewer = viewer;
        this.pipeEntities = new Map();
        this.faultEntities = new Map();
        this.simulationEntities = [];
    }

    extractCoordinates(geometryData) {
        if (!geometryData) return null;

        let coords = null;

        if (geometryData.coordinates) {
            coords = geometryData.coordinates;
        } else if (Array.isArray(geometryData) && geometryData.length > 0) {
            coords = geometryData;
        }

        if (!coords) return null;

        const srid = this.detectSrid(geometryData);
        if (srid && srid !== 4326) {
            console.warn(`检测到非WGS84坐标系 SRID:${srid}, EPSG:4326 to WGS84 transform needed`);
        }

        return this.normalizeCoordinates(coords);
    }

    normalizeCoordinates(coords) {
        if (!Array.isArray(coords) || coords.length === 0) return null;

        if (typeof coords[0] === 'number') {
            if (this.isLatLonSwapped(coords[0], coords[1])) {
                console.warn(`坐标疑似(lat,lon)顺序, 自动修正为(lon,lat): [${coords}]`);
                return [[coords[1], coords[0], coords[2] || 0]];
            }
            return [[coords[0], coords[1], coords[2] || 0]];
        }

        const result = [];
        for (const coord of coords) {
            if (!Array.isArray(coord) || coord.length < 2) continue;

            if (this.isLatLonSwapped(coord[0], coord[1])) {
                console.warn(`坐标疑似(lat,lon)顺序, 修正: [${coord[0]}, ${coord[1]}] -> [${coord[1]}, ${coord[0]}]`);
                result.push([coord[1], coord[0], coord[2] || 0]);
            } else {
                result.push([coord[0], coord[1], coord[2] || 0]);
            }
        }

        return result;
    }

    isLatLonSwapped(x, y) {
        if (Math.abs(x) > 180 || Math.abs(y) > 90) return false;
        if (Math.abs(x) <= 90 && Math.abs(y) > 90) return true;
        return false;
    }

    detectSrid(geometryData) {
        if (geometryData.crs) {
            if (geometryData.crs.properties && geometryData.crs.properties.name) {
                const name = geometryData.crs.properties.name;
                if (name.includes('4326')) return 4326;
                if (name.includes('4490')) return 4490;
                if (name.includes('3857')) return 3857;
                const match = name.match(/EPSG::(\d+)/);
                if (match) return parseInt(match[1]);
            }
        }
        return null;
    }

    renderPipe(pipeData) {
        const pipeConfig = Config.PIPE_COLORS[pipeData.pipeType] || Config.PIPE_COLORS.WATER;

        const coords = this.extractCoordinates(pipeData.geometry);
        if (!coords || coords.length < 2) {
            console.warn('管道数据缺少有效几何信息:', pipeData.pipeCode || pipeData.id);
            return null;
        }

        const positions = [];
        for (const coord of coords) {
            const height = this.resolveHeight(coord[2], pipeData.depth);
            positions.push(Cesium.Cartesian3.fromDegrees(coord[0], coord[1], height));
        }

        const entity = this.viewer.entities.add({
            id: `pipe_${pipeData.id}`,
            name: pipeData.pipeName || pipeData.pipeCode,
            polyline: {
                positions: positions,
                width: pipeConfig.width,
                material: pipeConfig.color,
                clampToGround: false
            },
            properties: {
                type: 'pipe',
                data: pipeData
            }
        });

        this.pipeEntities.set(pipeData.id, entity);
        return entity;
    }

    resolveHeight(zValue, depth) {
        if (zValue !== undefined && zValue !== null && !isNaN(zValue)) {
            if (zValue < 0 && depth && depth > 0) {
                return -zValue;
            }
            return zValue;
        }

        if (depth && depth > 0) {
            return -depth;
        }

        return 0;
    }

    renderMultiplePipes(pipesData) {
        pipesData.forEach(pipe => this.renderPipe(pipe));
        this.viewer.zoomTo(this.viewer.entities);
    }

    renderFaultPoint(faultData) {
        const color = Config.FAULT_COLORS[faultData.faultLevel] || Config.FAULT_COLORS.HIGH;

        let lon, lat, height;

        if (faultData.geometry) {
            const coords = this.extractCoordinates(faultData.geometry);
            if (coords && coords.length > 0) {
                lon = coords[0][0];
                lat = coords[0][1];
                height = coords[0][2] || 0;
            }
        }

        if (lon === undefined && faultData.longitude !== undefined) {
            lon = faultData.longitude;
            lat = faultData.latitude;
            height = faultData.height || 0;
        }

        if (lon === undefined) {
            console.warn('故障点缺少坐标:', faultData.faultCode);
            return null;
        }

        if (height < 0) {
            height = Math.abs(height);
        }

        const position = Cesium.Cartesian3.fromDegrees(lon, lat, height);

        const entity = this.viewer.entities.add({
            id: `fault_${faultData.id}`,
            name: `故障点: ${faultData.faultCode}`,
            position: position,
            point: {
                pixelSize: 15,
                color: color,
                outlineColor: Cesium.Color.WHITE,
                outlineWidth: 2
            },
            label: {
                text: faultData.faultCode,
                font: '12px sans-serif',
                fillColor: Cesium.Color.WHITE,
                outlineColor: Cesium.Color.BLACK,
                outlineWidth: 2,
                style: Cesium.LabelStyle.FILL_AND_OUTLINE,
                verticalOrigin: Cesium.VerticalOrigin.BOTTOM,
                pixelOffset: new Cesium.Cartesian2(0, -20)
            },
            properties: {
                type: 'fault',
                data: faultData
            }
        });

        this.faultEntities.set(faultData.id, entity);
        return entity;
    }

    renderMultipleFaults(faultsData) {
        faultsData.forEach(fault => this.renderFaultPoint(fault));
    }

    renderSimulation(simulationData) {
        this.clearSimulation();

        if (!simulationData.flowData || simulationData.flowData.length === 0) return;

        const pipeId = simulationData.pipeId;
        const pipeEntity = this.pipeEntities.get(pipeId);

        if (!pipeEntity) return;

        const positions = pipeEntity.polyline.positions.getValue();
        const flowData = simulationData.flowData;

        flowData.forEach((point, index) => {
            const positionIndex = Math.floor((point.distance / (flowData[flowData.length - 1].distance || 1)) * (positions.length - 1));
            const position = positions[Math.min(positionIndex, positions.length - 1)];

            const velocityRatio = point.velocity / (simulationData.averageVelocity * 2 || 1);
            const color = Cesium.Color.fromHsl(0.6 - velocityRatio * 0.6, 1, 0.5);

            const entity = this.viewer.entities.add({
                id: `sim_${pipeId}_${index}`,
                position: position,
                point: {
                    pixelSize: 8,
                    color: color,
                    outlineColor: Cesium.Color.WHITE,
                    outlineWidth: 1
                },
                properties: {
                    type: 'simulation',
                    data: point
                }
            });

            this.simulationEntities.push(entity);
        });
    }

    clearSimulation() {
        this.simulationEntities.forEach(entity => {
            this.viewer.entities.remove(entity);
        });
        this.simulationEntities = [];
    }

    toggleLayer(layerType, visible) {
        const typeMap = {
            'layerWater': 'WATER',
            'layerSewer': 'SEWER',
            'layerGas': 'GAS',
            'layerElectric': 'ELECTRIC',
            'layerFault': 'FAULT',
            'layerBim': 'BIM'
        };

        const targetType = typeMap[layerType];

        if (layerType === 'layerFault') {
            this.faultEntities.forEach(entity => {
                entity.show = visible;
            });
        } else if (layerType === 'layerBim') {
            return;
        } else {
            this.pipeEntities.forEach(entity => {
                const pipeType = entity.properties.data.getValue().pipeType;
                if (pipeType === targetType) {
                    entity.show = visible;
                }
            });
        }
    }

    clearAll() {
        this.pipeEntities.forEach(entity => this.viewer.entities.remove(entity));
        this.faultEntities.forEach(entity => this.viewer.entities.remove(entity));
        this.clearSimulation();
        this.pipeEntities.clear();
        this.faultEntities.clear();
    }

    getPipeEntity(id) {
        return this.pipeEntities.get(id);
    }

    getFaultEntity(id) {
        return this.faultEntities.get(id);
    }
}
