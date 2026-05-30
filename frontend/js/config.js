const Config = {
    API_BASE_URL: 'http://localhost:8080/api',
    CESIUM_ION_TOKEN: '',
    DEFAULT_CENTER: {
        lon: 116.390,
        lat: 39.900,
        height: 500
    },
    PIPE_COLORS: {
        WATER: {
            color: Cesium.Color.fromCssColorString('#2196F3'),
            width: 5
        },
        SEWER: {
            color: Cesium.Color.fromCssColorString('#795548'),
            width: 6
        },
        GAS: {
            color: Cesium.Color.fromCssColorString('#FF9800'),
            width: 4
        },
        ELECTRIC: {
            color: Cesium.Color.fromCssColorString('#9C27B0'),
            width: 4
        },
        TELECOM: {
            color: Cesium.Color.fromCssColorString('#4CAF50'),
            width: 3
        },
        HEATING: {
            color: Cesium.Color.fromCssColorString('#F44336'),
            width: 5
        }
    },
    FAULT_COLORS: {
        HIGH: Cesium.Color.fromCssColorString('#F44336'),
        MEDIUM: Cesium.Color.fromCssColorString('#FF9800'),
        LOW: Cesium.Color.fromCssColorString('#4CAF50')
    },
    SIMULATION: {
        defaultDensity: 1000,
        defaultViscosity: 0.001,
        resolution: 20
    }
};
