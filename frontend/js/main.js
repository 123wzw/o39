let viewer;
let pipeRenderer;
let bimManager;
let pipeRoaming;
let optimizedTileset;
let selectedEntity = null;
let useOptimizedRendering = true;

function initViewer() {
    if (Config.CESIUM_ION_TOKEN) {
        Cesium.Ion.defaultAccessToken = Config.CESIUM_ION_TOKEN;
    }

    viewer = new Cesium.Viewer('cesiumContainer', {
        terrainProvider: Cesium.createWorldTerrain(),
        animation: false,
        timeline: false,
        baseLayerPicker: true,
        geocoder: false,
        homeButton: true,
        sceneModePicker: true,
        navigationHelpButton: false,
        scene3DOnly: true,
        shouldAnimate: true
    });

    viewer.camera.setView({
        destination: Cesium.Cartesian3.fromDegrees(
            Config.DEFAULT_CENTER.lon,
            Config.DEFAULT_CENTER.lat,
            Config.DEFAULT_CENTER.height
        ),
        orientation: {
            heading: Cesium.Math.toRadians(0),
            pitch: Cesium.Math.toRadians(-45),
            roll: 0.0
        }
    });

    pipeRenderer = new PipeRenderer(viewer);
    bimManager = new BimManager(viewer);
    pipeRoaming = new PipeRoaming(viewer);

    setupSceneOptimizations();

    setupEventHandlers();

    startPerformanceMonitor();

    setTimeout(() => {
        document.getElementById('loadingOverlay').style.display = 'none';
    }, 1500);
}

function setupSceneOptimizations() {
    const scene = viewer.scene;

    scene.maximumScreenSpaceError = 16;
    scene.requestRenderMode = true;
    scene.maximumRenderTimeChange = 0.5;

    scene.fog.enabled = true;
    scene.fog.density = 0.0002;
    scene.fog.minimumBrightness = 0.1;

    if (scene.globe) {
        scene.globe.enableLighting = false;
        scene.globe.depthTestAgainstTerrain = false;
        scene.globe.tileCacheSize = 20;
    }

    viewer.resolutionScale = window.devicePixelRatio > 1 ? 0.8 : 1.0;

    scene.renderError.addEventListener((scene, error) => {
        console.error('渲染错误:', error);
    });
}

function setupEventHandlers() {
    const handler = new Cesium.ScreenSpaceEventHandler(viewer.scene.canvas);

    handler.setInputAction((movement) => {
        const pickedFeature = viewer.scene.pick(movement.position);
        if (Cesium.defined(pickedFeature) && pickedFeature.id) {
            const entity = pickedFeature.id;
            selectedEntity = entity;
            showEntityInfo(entity);
        }
    }, Cesium.ScreenSpaceEventType.LEFT_CLICK);

    document.getElementById('useOptimizedRendering').addEventListener('change', (e) => {
        useOptimizedRendering = e.target.checked;
        if (useOptimizedRendering) {
            pipeRenderer.clearAll();
            if (optimizedTileset) {
                optimizedTileset.isEnabled = true;
            }
        } else {
            if (optimizedTileset) {
                optimizedTileset.isEnabled = false;
            }
        }
        viewer.scene.requestRender();
    });

    document.getElementById('btnLoadPipes').addEventListener('click', loadPipeData);
    document.getElementById('btnLoadDemo').addEventListener('click', loadDemoData);
    document.getElementById('btnGenerateTileset').addEventListener('click', generateTileset);

    document.getElementById('btnQuery').addEventListener('click', queryFaultPoints);
    document.getElementById('btnClear').addEventListener('click', clearQueryResults);

    document.getElementById('btnSimulate').addEventListener('click', runSimulation);

    document.getElementById('btnUploadBim').addEventListener('click', uploadBimModel);
    document.getElementById('btnLoadBim').addEventListener('click', loadBimModels);

    document.getElementById('btnRoam').addEventListener('click', () => pipeRoaming.startFirstPersonRoaming());
    document.getElementById('btnRoamPath').addEventListener('click', startPathRoaming);
    document.getElementById('btnStopRoam').addEventListener('click', () => pipeRoaming.stopRoaming());

    ['layerWater', 'layerSewer', 'layerGas', 'layerElectric', 'layerFault', 'layerBim'].forEach(id => {
        document.getElementById(id).addEventListener('change', (e) => {
            if (id === 'layerBim') {
                bimManager.toggleBimLayer(e.target.checked);
            } else {
                pipeRenderer.toggleLayer(id, e.target.checked);
            }
        });
    });

    viewer.camera.changed.addEventListener(() => {
        if (useOptimizedRendering && optimizedTileset) {
            optimizedTileset.updateVisibility();
        }
    });
}

function showEntityInfo(entity) {
    const infoPanel = document.getElementById('infoContent');
    const properties = entity.properties;

    if (!properties) {
        infoPanel.innerHTML = '暂无详细信息';
        return;
    }

    const type = properties.type ? properties.type.getValue() : 'unknown';
    const data = properties.data ? properties.data.getValue() : null;

    if (!data) {
        infoPanel.innerHTML = '数据加载中...';
        return;
    }

    let html = `<strong>类型:</strong> ${type}<br>`;

    if (type === 'pipe' || type === 'pipe_tile') {
        html += `
            <strong>管道编号:</strong> ${data.pipeCode || data.properties?.pipeCode || '-'}<br>
            <strong>管道名称:</strong> ${data.pipeName || data.properties?.pipeName || '-'}<br>
            <strong>管道类型:</strong> ${data.pipeType || data.properties?.pipeType || '-'}<br>
            <strong>直径:</strong> ${data.diameter || data.properties?.diameter || '-'} m<br>
            <strong>材质:</strong> ${data.material || data.properties?.material || '-'}<br>
            <strong>长度:</strong> ${data.length || data.properties?.length || '-'} m<br>
            <strong>状态:</strong> ${data.status || data.properties?.status || '-'}
        `;
    } else if (type === 'fault') {
        html += `
            <strong>故障编号:</strong> ${data.faultCode || '-'}<br>
            <strong>故障类型:</strong> ${data.faultType || '-'}<br>
            <strong>严重程度:</strong> ${data.faultLevel || '-'}<br>
            <strong>描述:</strong> ${data.description || '-'}<br>
            <strong>关联管道:</strong> ${data.pipeCode || '-'}<br>
            <strong>状态:</strong> ${data.status || '-'}
        `;
    } else if (type === 'bim') {
        html += `
            <strong>模型名称:</strong> ${data.modelName || '-'}<br>
            <strong>模型类型:</strong> ${data.modelType || '-'}<br>
            <strong>文件格式:</strong> ${data.fileFormat || '-'}<br>
            <strong>描述:</strong> ${data.description || '-'}
        `;
    }

    infoPanel.innerHTML = html;
}

async function loadPipeData() {
    try {
        const pipes = await API.pipes.getAll();

        if (useOptimizedRendering) {
            await initOptimizedTileset(pipes);
        } else {
            pipeRenderer.renderMultiplePipes(pipes);
        }

        const faults = await API.query.faultPoints({});
        if (faults.faultPoints) {
            pipeRenderer.renderMultipleFaults(faults.faultPoints);
        }

        alert(`加载成功: ${pipes.length} 条管道`);
    } catch (error) {
        console.error('加载数据失败:', error);
        alert('加载数据失败，请确保后端服务已启动');
    }
}

async function initOptimizedTileset(pipes) {
    if (!optimizedTileset) {
        optimizedTileset = new OptimizedTilesetManager(viewer);
        await optimizedTileset.init();
    }

    await optimizedTileset.loadPipeData(pipes);
    console.log('优化渲染器已启用');
}

function loadDemoData() {
    pipeRenderer.clearAll();
    if (optimizedTileset) {
        optimizedTileset.destroy();
        optimizedTileset = null;
    }

    const baseLon = 116.390;
    const baseLat = 39.900;

    const demoPipes = [];
    const pipeTypes = ['WATER', 'SEWER', 'GAS', 'ELECTRIC'];
    const materials = ['PVC', 'STEEL', 'CONCRETE', 'PE'];

    const gridSize = 0.002;
    for (let gridX = 0; gridX < 8; gridX++) {
        for (let gridY = 0; gridY < 8; gridY++) {
            const pipeCount = 2 + Math.floor(Math.random() * 4);
            for (let i = 0; i < pipeCount; i++) {
                const startLon = baseLon + (gridX - 4) * gridSize + Math.random() * gridSize;
                const startLat = baseLat + (gridY - 4) * gridSize + Math.random() * gridSize;
                const endLon = startLon + (Math.random() - 0.5) * gridSize * 1.5;
                const endLat = startLat + (Math.random() - 0.5) * gridSize * 1.5;
                const depth = 1 + Math.random() * 3;

                const midLon = (startLon + endLon) / 2 + (Math.random() - 0.5) * gridSize * 0.3;
                const midLat = (startLat + endLat) / 2 + (Math.random() - 0.5) * gridSize * 0.3;

                demoPipes.push({
                    id: gridX * 800 + gridY * 100 + i + 1,
                    pipeCode: `DEMO_PIPE_${String(gridX * 800 + gridY * 100 + i + 1).padStart(5, '0')}`,
                    pipeName: `演示管道_${gridX}_${gridY}_${i}`,
                    pipeType: pipeTypes[Math.floor(Math.random() * pipeTypes.length)],
                    diameter: 0.3 + Math.random() * 0.8,
                    material: materials[Math.floor(Math.random() * materials.length)],
                    depth: depth,
                    length: 50 + Math.random() * 150,
                    status: 'ACTIVE',
                    geometry: {
                        type: 'LineString',
                        crs: {
                            type: 'name',
                            properties: { name: 'urn:ogc:def:crs:EPSG::4326' }
                        },
                        coordinates: [
                            [startLon, startLat, -depth],
                            [midLon, midLat, -depth - Math.random() * 0.5],
                            [endLon, endLat, -depth]
                        ]
                    }
                });
            }
        }
    }

    if (useOptimizedRendering) {
        initOptimizedTileset(demoPipes);
    } else {
        pipeRenderer.renderMultiplePipes(demoPipes);
    }

    const demoFaults = [];
    const faultTypes = ['LEAK', 'BLOCKAGE', 'BREAK', 'CORROSION'];
    const faultLevels = ['HIGH', 'MEDIUM', 'LOW'];

    for (let i = 0; i < 15; i++) {
        const pipe = demoPipes[Math.floor(Math.random() * demoPipes.length)];
        const coordIndex = Math.floor(Math.random() * pipe.geometry.coordinates.length);
        const coord = pipe.geometry.coordinates[coordIndex];

        demoFaults.push({
            id: i + 1,
            faultCode: `DEMO_FLT_${String(i + 1).padStart(3, '0')}`,
            faultType: faultTypes[Math.floor(Math.random() * faultTypes.length)],
            faultLevel: faultLevels[Math.floor(Math.random() * faultLevels.length)],
            description: '演示故障点',
            longitude: coord[0] + (Math.random() - 0.5) * 0.0005,
            latitude: coord[1] + (Math.random() - 0.5) * 0.0005,
            height: Math.abs(coord[2]),
            pipeId: pipe.id,
            pipeCode: pipe.pipeCode,
            status: 'REPORTED',
            reportTime: new Date().toISOString()
        });
    }

    pipeRenderer.renderMultipleFaults(demoFaults);

    viewer.camera.flyTo({
        destination: Cesium.Cartesian3.fromDegrees(baseLon, baseLat, 800),
        orientation: {
            heading: Cesium.Math.toRadians(0),
            pitch: Cesium.Math.toRadians(-60),
            roll: 0.0
        },
        duration: 2
    });

    alert(`演示数据加载完成: ${demoPipes.length} 条管道, ${demoFaults.length} 个故障点`);
    console.log('当前LOD配置:', optimizedTileset ? '优化渲染器(已启用)' : '传统渲染');
}

async function generateTileset() {
    try {
        const response = await fetch(`${Config.API_BASE_URL}/tileset/regenerate`, {
            method: 'POST'
        });
        const result = await response.json();
        alert(`3DTiles生成成功！耗时: ${result.durationMs}ms`);
        console.log('Tileset生成结果:', result);
    } catch (error) {
        console.error('生成3DTiles失败:', error);
        alert('生成失败，请确保后端服务已启动');
    }
}

function startPerformanceMonitor() {
    setInterval(() => {
        if (!viewer) return;

        const camera = viewer.camera;
        const camHeight = camera.positionCartographic.height.toFixed(0);
        const stats = optimizedTileset && optimizedTileset.isEnabled ?
            optimizedTileset.getStats() : {
                renderedPipes: pipeRenderer.pipeEntities.size,
                totalPipes: '-',
                lodLevel: '-',
                fps: '-'
            };

        document.getElementById('statFps').textContent = stats.fps || '-';
        document.getElementById('statLod').textContent = stats.lodLevel != null ? stats.lodLevel : '-';
        document.getElementById('statPipes').textContent = stats.renderedPipes || '-';
        document.getElementById('statTotalPipes').textContent = stats.totalPipes || '-';
        document.getElementById('statHeight').textContent = camHeight;
        document.getElementById('statFrameTime').textContent = stats.frameTime != null ?
            (stats.frameTime).toFixed(1) : '-';
    }, 500);
}

async function queryFaultPoints() {
    const lon = parseFloat(document.getElementById('queryLon').value);
    const lat = parseFloat(document.getElementById('queryLat').value);
    const radius = parseFloat(document.getElementById('queryRadius').value);
    const faultType = document.getElementById('faultType').value;

    try {
        const result = await API.query.faultPoints({
            longitude: lon,
            latitude: lat,
            searchRadius: radius,
            faultType: faultType
        });

        pipeRenderer.faultEntities.forEach(entity => {
            viewer.entities.remove(entity);
        });
        pipeRenderer.faultEntities.clear();

        if (result.faultPoints && result.faultPoints.length > 0) {
            pipeRenderer.renderMultipleFaults(result.faultPoints);
            alert(`查询到 ${result.faultPoints.length} 个故障点`);
        } else {
            alert('未查询到故障点');
        }

        showQueryArea(lon, lat, radius);

    } catch (error) {
        console.error('查询失败:', error);
        alert('查询失败，请确保后端服务已启动');
    }
}

function showQueryArea(lon, lat, radius) {
    viewer.entities.removeById('queryArea');

    const positions = [];
    const steps = 64;
    for (let i = 0; i <= steps; i++) {
        const angle = (i / steps) * Math.PI * 2;
        const r = radius / 111000;
        positions.push(Cesium.Cartesian3.fromDegrees(
            lon + r * Math.cos(angle),
            lat + r * Math.sin(angle),
            0
        ));
    }

    viewer.entities.add({
        id: 'queryArea',
        polygon: {
            hierarchy: positions,
            material: Cesium.Color.fromCssColorString('#FF5722').withAlpha(0.2),
            outline: true,
            outlineColor: Cesium.Color.fromCssColorString('#FF5722'),
            outlineWidth: 2
        }
    });
}

function clearQueryResults() {
    viewer.entities.removeById('queryArea');
    pipeRenderer.faultEntities.forEach(entity => {
        viewer.entities.remove(entity);
    });
    pipeRenderer.faultEntities.clear();
}

async function runSimulation() {
    const pipeId = document.getElementById('simPipeId').value;
    const inletPressure = parseFloat(document.getElementById('inletPressure').value);
    const outletPressure = parseFloat(document.getElementById('outletPressure').value);

    if (!pipeId) {
        alert('请输入管道ID');
        return;
    }

    try {
        const result = await API.pipes.simulate(pipeId, {
            pipeId: parseInt(pipeId),
            inletPressure: inletPressure,
            outletPressure: outletPressure,
            fluidDensity: Config.SIMULATION.defaultDensity,
            fluidViscosity: Config.SIMULATION.defaultViscosity,
            resolution: Config.SIMULATION.resolution
        });

        pipeRenderer.renderSimulation(result);

        const html = `
            <strong>仿真结果:</strong><br>
            平均流速: ${result.averageVelocity.toFixed(3)} m/s<br>
            平均压力: ${(result.averagePressure / 1000).toFixed(2)} kPa<br>
            流量: ${(result.flowRate * 3600).toFixed(2)} m³/h
        `;
        document.getElementById('simulationResult').innerHTML = html;

    } catch (error) {
        console.error('仿真失败:', error);
        alert('仿真失败，使用本地演示模式');
        runDemoSimulation(pipeId);
    }
}

function runDemoSimulation(pipeId) {
    const demoData = {
        pipeId: parseInt(pipeId),
        averageVelocity: 1.5 + Math.random(),
        averagePressure: 250000,
        flowRate: 0.3,
        flowData: []
    };

    for (let i = 0; i <= 20; i++) {
        demoData.flowData.push({
            distance: i * 5,
            velocity: 1.2 + Math.random() * 0.8,
            pressure: 300000 - i * 5000,
            reynoldsNumber: 50000 + Math.random() * 20000,
            frictionFactor: 0.02 + Math.random() * 0.01
        });
    }

    pipeRenderer.renderSimulation(demoData);

    const html = `
        <strong>演示仿真结果:</strong><br>
        平均流速: ${demoData.averageVelocity.toFixed(3)} m/s<br>
        平均压力: ${(demoData.averagePressure / 1000).toFixed(2)} kPa<br>
        流量: ${(demoData.flowRate * 3600).toFixed(2)} m³/h
    `;
    document.getElementById('simulationResult').innerHTML = html;
}

async function uploadBimModel() {
    const fileInput = document.getElementById('bimFileInput');
    const modelName = document.getElementById('bimModelName').value;
    const lon = parseFloat(document.getElementById('bimLon').value);
    const lat = parseFloat(document.getElementById('bimLat').value);
    const height = parseFloat(document.getElementById('bimHeight').value);

    if (!fileInput.files || fileInput.files.length === 0) {
        alert('请选择BIM模型文件');
        return;
    }

    if (!modelName) {
        alert('请输入模型名称');
        return;
    }

    const formData = new FormData();
    formData.append('file', fileInput.files[0]);
    formData.append('modelName', modelName);
    formData.append('modelType', 'GENERIC');
    formData.append('centerLongitude', lon);
    formData.append('centerLatitude', lat);
    formData.append('centerHeight', height);

    try {
        const result = await API.bim.upload(formData);
        console.log('上传成功:', result);
        alert('BIM模型上传成功');
        await bimManager.loadBimModel(result);
    } catch (error) {
        console.error('上传失败:', error);
        alert('上传失败，请确保后端服务已启动');
    }
}

async function loadBimModels() {
    try {
        const models = await bimManager.loadAllBimModels();
        alert(`加载了 ${models.length} 个BIM模型`);
    } catch (error) {
        console.error('加载BIM模型失败:', error);
        alert('加载BIM模型失败');
    }
}

function startPathRoaming() {
    const demoPath = [
        [116.389, 39.899, 0],
        [116.390, 39.900, 0],
        [116.391, 39.900, 0],
        [116.391, 39.901, 0],
        [116.390, 39.901, 0]
    ];

    pipeRoaming.startPathRoaming(demoPath, {
        speed: 20,
        height: 10
    });
}

document.addEventListener('DOMContentLoaded', initViewer);
