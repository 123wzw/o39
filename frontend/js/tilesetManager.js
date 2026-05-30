class TilesetManager {
    constructor(viewer) {
        this.viewer = viewer;
        this.loadedTiles = new Map();
        this.visibleTiles = new Set();
        this.isEnabled = false;
        this.tilesetUrl = `${Config.API_BASE_URL}/tileset/tileset.json`;
        this.tilesetRoot = null;
        this.cameraHeight = 0;
        this.updateInterval = null;
        this.stats = {
            loadedCount: 0,
            visibleCount: 0,
            renderTime: 0,
            lastUpdate: 0
        };

        this.LOD_THRESHOLDS = [5000, 2000, 500, 0];
    }

    async init() {
        try {
            const response = await fetch(this.tilesetUrl);
            if (!response.ok) {
                console.warn('Tileset不存在，将使用传统渲染模式');
                return false;
            }

            this.tilesetRoot = await response.json();
            this.isEnabled = true;

            this.startUpdateLoop();

            console.log('3DTiles初始化成功');
            return true;
        } catch (error) {
            console.warn('3DTiles初始化失败:', error.message);
            return false;
        }
    }

    startUpdateLoop() {
        this.updateInterval = setInterval(() => {
            if (!this.isEnabled) return;

            const now = performance.now();
            if (now - this.stats.lastUpdate < 200) return;
            this.stats.lastUpdate = now;

            this.updateVisibility();
        }, 500);
    }

    updateVisibility() {
        const camera = this.viewer.camera;
        const position = camera.positionCartographic;
        this.cameraHeight = position.height;

        if (!this.tilesetRoot || !this.tilesetRoot.root) {
            return;
        }

        const startTime = performance.now();

        this.processTile(this.tilesetRoot.root, this.cameraHeight);

        this.stats.renderTime = performance.now() - startTime;
        this.stats.visibleCount = this.visibleTiles.size;
    }

    processTile(tile, cameraHeight) {
        if (!tile) return;

        const distance = this.getCameraToTileDistance(tile);

        if (!this.isTileInView(tile)) {
            this.hideTile(tile);
            return;
        }

        if (tile.children && tile.children.length > 0) {
            const needsRefine = cameraHeight < tile.geometricError * 10;

            if (needsRefine) {
                this.hideTile(tile);

                for (const child of tile.children) {
                    this.processTile(child, cameraHeight);
                }
            } else {
                this.showTile(tile);

                for (const child of tile.children) {
                    this.hideTile(child);
                }
            }
        } else {
            this.showTile(tile);
        }
    }

    isTileInView(tile) {
        if (!tile.boundingVolume || !tile.boundingVolume.region) {
            return true;
        }

        const region = tile.boundingVolume.region;
        const camera = this.viewer.camera;
        const camPos = camera.positionCartographic;

        const west = region[0];
        const south = region[1];
        const east = region[2];
        const north = region[3];

        const camLon = camPos.longitude;
        const camLat = camPos.latitude;

        const margin = 0.02;
        return camLon >= west - margin && camLon <= east + margin &&
               camLat >= south - margin && camLat <= north + margin;
    }

    getCameraToTileDistance(tile) {
        if (!tile.boundingVolume || !tile.boundingVolume.region) {
            return this.cameraHeight;
        }

        const region = tile.boundingVolume.region;
        const centerLon = (region[0] + region[2]) / 2;
        const centerLat = (region[1] + region[3]) / 2;

        const camera = this.viewer.camera;
        const camPos = camera.positionCartographic;

        const dx = centerLon - camPos.longitude;
        const dy = centerLat - camPos.latitude;

        return Math.sqrt(dx * dx + dy * dy) * 111000 + camPos.height;
    }

    async showTile(tile) {
        const tileId = tile.contentUri || tile.id || JSON.stringify(tile.boundingVolume);

        if (this.visibleTiles.has(tileId)) {
            return;
        }

        if (this.loadedTiles.has(tileId)) {
            const entities = this.loadedTiles.get(tileId);
            entities.forEach(e => e.show = true);
            this.visibleTiles.add(tileId);
            return;
        }

        if (!tile.contentUri) return;

        try {
            const contentUrl = `${Config.API_BASE_URL}/tileset/${tile.contentUri}`;
            const response = await fetch(contentUrl);

            if (!response.ok) return;

            const content = await response.json();
            const entities = this.renderTileContent(content, tileId);

            this.loadedTiles.set(tileId, entities);
            this.visibleTiles.add(tileId);
            this.stats.loadedCount++;

            console.debug(`瓦片加载: ${tileId}, ${content.features?.length || 0} 个要素`);
        } catch (error) {
            console.warn('瓦片加载失败:', tileId, error);
        }
    }

    hideTile(tile) {
        const tileId = tile.contentUri || tile.id || JSON.stringify(tile.boundingVolume);

        if (!this.visibleTiles.has(tileId)) {
            return;
        }

        if (this.loadedTiles.has(tileId)) {
            const entities = this.loadedTiles.get(tileId);
            entities.forEach(e => e.show = false);
        }

        this.visibleTiles.delete(tileId);

        if (tile.children) {
            for (const child of tile.children) {
                this.hideTile(child);
            }
        }
    }

    renderTileContent(content, tileId) {
        const entities = [];
        const features = content.features || [];

        for (const feature of features) {
            if (!feature.coordinates || feature.coordinates.length < 2) continue;

            const positions = feature.coordinates.map(coord =>
                Cesium.Cartesian3.fromDegrees(coord[0], coord[1], coord[2] || 0)
            );

            const color = Cesium.Color.fromCssColorString(feature.color || '#2196F3');

            const entity = this.viewer.entities.add({
                id: `tile_${tileId}_${feature.pipeCode}`,
                name: feature.pipeCode,
                polyline: {
                    positions: positions,
                    width: feature.width || 3,
                    material: color.withAlpha(0.9),
                    clampToGround: false
                },
                properties: {
                    type: 'pipe_tile',
                    tileId: tileId,
                    lod: content.lod,
                    data: feature
                }
            });

            entities.push(entity);
        }

        return entities;
    }

    clearAll() {
        this.loadedTiles.forEach((entities, tileId) => {
            entities.forEach(e => this.viewer.entities.remove(e));
        });
        this.loadedTiles.clear();
        this.visibleTiles.clear();
        this.stats.loadedCount = 0;
        this.stats.visibleCount = 0;
    }

    destroy() {
        this.isEnabled = false;
        if (this.updateInterval) {
            clearInterval(this.updateInterval);
            this.updateInterval = null;
        }
        this.clearAll();
    }

    getStats() {
        return {
            ...this.stats,
            cameraHeight: this.cameraHeight.toFixed(0),
            currentLod: this.getCurrentLodLevel()
        };
    }

    getCurrentLodLevel() {
        const height = this.cameraHeight;
        if (height > 5000) return 0;
        if (height > 2000) return 1;
        if (height > 500) return 2;
        return 3;
    }

    async regenerateTileset() {
        try {
            this.destroy();

            const response = await fetch(`${Config.API_BASE_URL}/tileset/regenerate`, {
                method: 'POST'
            });

            const result = await response.json();
            console.log('Tileset重新生成:', result);

            await this.init();
            return result;
        } catch (error) {
            console.error('重新生成Tileset失败:', error);
            throw error;
        }
    }
}
