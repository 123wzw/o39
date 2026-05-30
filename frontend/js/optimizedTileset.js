class OptimizedTilesetManager {
    constructor(viewer) {
        this.viewer = viewer;
        this.isEnabled = false;
        this.tileCache = new Map();
        this.visibleTileIds = new Set();
        this.polylineCollection = null;
        this.updateThrottled = null;
        this.lastUpdateTime = 0;

        this.stats = {
            renderedPipes: 0,
            totalPipes: 0,
            tileLoadCount: 0,
            fps: 0,
            frameTime: 0
        };

        this.LOD_CONFIG = [
            { minHeight: 5000, simplifyLevel: 3, showLabels: false, maxDistance: 20000 },
            { minHeight: 2000, simplifyLevel: 2, showLabels: false, maxDistance: 10000 },
            { minHeight: 500, simplifyLevel: 1, showLabels: false, maxDistance: 3000 },
            { minHeight: 0, simplifyLevel: 0, showLabels: true, maxDistance: 1000 }
        ];

        this.currentLodLevel = 0;
    }

    async init() {
        try {
            this.polylineCollection = new Cesium.PolylineCollection();
            this.viewer.scene.primitives.add(this.polylineCollection);

            this.setupSceneOptimizations();

            this.updateThrottled = this.throttle(() => this.updateVisibility(), 200);
            this.viewer.scene.postRender.addEventListener(() => this.onPostRender());

            this.isEnabled = true;
            console.log('优化后的3DTiles管理器初始化成功');
            return true;
        } catch (error) {
            console.error('初始化失败:', error);
            return false;
        }
    }

    setupSceneOptimizations() {
        const scene = this.viewer.scene;

        scene.maximumScreenSpaceError = 16;
        scene.requestRenderMode = true;
        scene.maximumRenderTimeChange = 0.25;

        scene.fog.enabled = true;
        scene.fog.density = 0.0002;

        const globe = scene.globe;
        if (globe) {
            globe.enableLighting = false;
            globe.depthTestAgainstTerrain = false;
        }

        this.viewer.resolutionScale = window.devicePixelRatio > 1 ? 0.8 : 1.0;
    }

    async loadPipeData(pipes) {
        this.stats.totalPipes = pipes.length;

        const spatialIndex = this.buildSpatialIndex(pipes);

        for (let lod = 0; lod < 4; lod++) {
            for (const [tileKey, tilePipes] of spatialIndex.entries()) {
                const simplifiedPipes = this.simplifyPipes(tilePipes, lod);
                const tileId = `lod${lod}_${tileKey}`;

                this.tileCache.set(tileId, {
                    lod,
                    tileKey,
                    pipes: simplifiedPipes,
                    boundingVolume: this.calculateTileBounds(simplifiedPipes),
                    loaded: false
                });
            }
        }

        this.stats.tileLoadCount = this.tileCache.size;
        console.log(`空间索引构建完成: ${this.stats.tileLoadCount} 个瓦片, ${pipes.length} 条管线`);
    }

    buildSpatialIndex(pipes) {
        const grid = new Map();
        const gridSize = 0.01;

        for (const pipe of pipes) {
            if (!pipe.geometry || !pipe.geometry.coordinates) continue;

            const coords = pipe.geometry.coordinates;
            const centerLon = coords.reduce((s, c) => s + c[0], 0) / coords.length;
            const centerLat = coords.reduce((s, c) => s + c[1], 0) / coords.length;

            const gridX = Math.floor(centerLon / gridSize);
            const gridY = Math.floor(centerLat / gridSize);
            const tileKey = `${gridX}_${gridY}`;

            if (!grid.has(tileKey)) {
                grid.set(tileKey, []);
            }
            grid.get(tileKey).push(pipe);
        }

        return grid;
    }

    simplifyPipes(pipes, lodLevel) {
        if (lodLevel === 0) return pipes;

        const tolerance = [0, 0.0005, 0.002, 0.01][lodLevel];

        return pipes.map(pipe => {
            const coords = pipe.geometry.coordinates;

            if (coords.length <= 2) return pipe;

            const simplified = [coords[0]];
            let lastCoord = coords[0];

            for (let i = 1; i < coords.length - 1; i++) {
                const dist = Math.sqrt(
                    Math.pow(coords[i][0] - lastCoord[0], 2) +
                    Math.pow(coords[i][1] - lastCoord[1], 2)
                );

                if (dist > tolerance) {
                    simplified.push(coords[i]);
                    lastCoord = coords[i];
                }
            }

            simplified.push(coords[coords.length - 1]);

            return {
                ...pipe,
                geometry: {
                    ...pipe.geometry,
                    coordinates: simplified
                }
            };
        });
    }

    calculateTileBounds(pipes) {
        let minLon = Infinity, maxLon = -Infinity;
        let minLat = Infinity, maxLat = -Infinity;

        for (const pipe of pipes) {
            for (const coord of pipe.geometry.coordinates) {
                minLon = Math.min(minLon, coord[0]);
                maxLon = Math.max(maxLon, coord[0]);
                minLat = Math.min(minLat, coord[1]);
                maxLat = Math.max(maxLat, coord[1]);
            }
        }

        return { minLon, maxLon, minLat, maxLat };
    }

    updateVisibility() {
        if (!this.isEnabled) return;

        const camera = this.viewer.camera;
        const camPos = camera.positionCartographic;
        const camLon = camPos.longitude;
        const camLat = camPos.latitude;
        const camHeight = camPos.height;

        let lodLevel = 0;
        for (let i = 0; i < this.LOD_CONFIG.length; i++) {
            if (camHeight >= this.LOD_CONFIG[i].minHeight) {
                lodLevel = i;
                break;
            }
        }
        if (camHeight < this.LOD_CONFIG[this.LOD_CONFIG.length - 1].minHeight) {
            lodLevel = this.LOD_CONFIG.length - 1;
        }

        this.currentLodLevel = lodLevel;

        const viewDistance = this.LOD_CONFIG[lodLevel].maxDistance;
        const viewMargin = viewDistance / 111000;

        const minLon = camLon - viewMargin;
        const maxLon = camLon + viewMargin;
        const minLat = camLat - viewMargin;
        const maxLat = camLat + viewMargin;

        this.updateRendering(lodLevel, minLon, maxLon, minLat, maxLat, camLon, camLat, camHeight);
    }

    updateRendering(lodLevel, minLon, maxLon, minLat, maxLat, camLon, camLat, camHeight) {
        const gridSize = 0.01;
        const minGridX = Math.floor(minLon / gridSize);
        const maxGridX = Math.floor(maxLon / gridSize);
        const minGridY = Math.floor(minLat / gridSize);
        const maxGridY = Math.floor(maxLat / gridSize);

        const newVisibleTiles = new Set();

        for (let gx = minGridX; gx <= maxGridX; gx++) {
            for (let gy = minGridY; gy <= maxGridY; gy++) {
                const tileKey = `${gx}_${gy}`;

                for (let lod = 0; lod <= lodLevel; lod++) {
                    const tileId = `lod${lod}_${tileKey}`;
                    if (this.tileCache.has(tileId)) {
                        newVisibleTiles.add(tileId);
                    }
                }
            }
        }

        const toRemove = [...this.visibleTileIds].filter(id => !newVisibleTiles.has(id));
        const toAdd = [...newVisibleTiles].filter(id => !this.visibleTileIds.has(id));

        if (toRemove.length > 0 || toAdd.length > 0) {
            this.renderTiles(toAdd, toRemove, lodLevel, camLon, camLat, camHeight);
        }

        this.visibleTileIds = newVisibleTiles;
    }

    renderTiles(toAdd, toRemove, lodLevel, camLon, camLat, camHeight) {
        this.polylineCollection.removeAll();

        let renderCount = 0;
        const maxRender = 200 + (3 - lodLevel) * 300;

        const allPipes = [];
        for (const tileId of this.visibleTileIds) {
            const tile = this.tileCache.get(tileId);
            if (tile && tile.lod <= lodLevel) {
                for (const pipe of tile.pipes) {
                    const coords = pipe.geometry.coordinates;
                    const pipeCenterLon = coords.reduce((s, c) => s + c[0], 0) / coords.length;
                    const pipeCenterLat = coords.reduce((s, c) => s + c[1], 0) / coords.length;
                    const distance = Math.sqrt(
                        Math.pow((pipeCenterLon - camLon) * 111000, 2) +
                        Math.pow((pipeCenterLat - camLat) * 111000, 2)
                    );

                    allPipes.push({ pipe, distance });
                }
            }
        }

        allPipes.sort((a, b) => a.distance - b.distance);

        const config = this.LOD_CONFIG[lodLevel];

        for (const { pipe, distance } of allPipes) {
            if (renderCount >= maxRender) break;
            if (distance > config.maxDistance) break;

            this.renderSinglePipe(pipe, lodLevel);
            renderCount++;
        }

        this.stats.renderedPipes = renderCount;

        if (!this.viewer.scene.requestRenderMode) {
            this.viewer.scene.requestRender();
        }
    }

    renderSinglePipe(pipe, lodLevel) {
        const coords = pipe.geometry.coordinates;
        if (coords.length < 2) return;

        const positions = [];
        for (const coord of coords) {
            positions.push(Cesium.Cartesian3.fromDegrees(
                coord[0], coord[1], (coord[2] || 0)
            ));
        }

        const pipeColor = Config.PIPE_COLORS[pipe.pipeType] || Config.PIPE_COLORS.WATER;
        const width = pipeColor.width * Math.max(0.5, 1 - lodLevel * 0.2);

        this.polylineCollection.add({
            positions: positions,
            width: width,
            material: Cesium.Color.fromCssColorString(pipeColor.color.toCssColorString()).withAlpha(0.85),
            id: pipe.id
        });
    }

    onPostRender() {
        const now = performance.now();
        const delta = now - this.lastUpdateTime;

        if (delta > 500) {
            this.stats.fps = Math.round(1000 / (this.stats.frameTime || 16));
            this.lastUpdateTime = now;
        }

        this.stats.frameTime = delta;

        if (this.updateThrottled) {
            this.updateThrottled();
        }
    }

    throttle(func, limit) {
        let lastCall = 0;
        return function(...args) {
            const now = Date.now();
            if (now - lastCall < limit) return;
            lastCall = now;
            return func.apply(this, args);
        };
    }

    getStats() {
        return {
            ...this.stats,
            lodLevel: this.currentLodLevel,
            visibleTiles: this.visibleTileIds.size
        };
    }

    destroy() {
        this.isEnabled = false;

        if (this.polylineCollection) {
            this.viewer.scene.primitives.remove(this.polylineCollection);
            this.polylineCollection = null;
        }

        this.tileCache.clear();
        this.visibleTileIds.clear();
    }
}
