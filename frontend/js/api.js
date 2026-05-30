const API = {
    async request(endpoint, options = {}) {
        const url = `${Config.API_BASE_URL}${endpoint}`;
        const defaultOptions = {
            headers: {
                'Content-Type': 'application/json'
            }
        };

        try {
            const response = await fetch(url, { ...defaultOptions, ...options });
            if (!response.ok) {
                throw new Error(`HTTP error! status: ${response.status}`);
            }
            return await response.json();
        } catch (error) {
            console.error('API请求失败:', error);
            throw error;
        }
    },

    pipes: {
        async getAll() {
            return API.request('/pipes');
        },

        async getById(id) {
            return API.request(`/pipes/${id}`);
        },

        async getByType(type) {
            return API.request(`/pipes/type/${type}`);
        },

        async create(pipeData) {
            return API.request('/pipes', {
                method: 'POST',
                body: JSON.stringify(pipeData)
            });
        },

        async update(id, pipeData) {
            return API.request(`/pipes/${id}`, {
                method: 'PUT',
                body: JSON.stringify(pipeData)
            });
        },

        async delete(id) {
            return API.request(`/pipes/${id}`, {
                method: 'DELETE'
            });
        },

        async findNearby(lon, lat, height = 0, distance = 50) {
            return API.request(`/pipes/nearby?lon=${lon}&lat=${lat}&height=${height}&distance=${distance}`);
        },

        async simulate(id, params) {
            return API.request(`/pipes/${id}/simulate`, {
                method: 'POST',
                body: JSON.stringify(params)
            });
        }
    },

    query: {
        async faultPoints(params) {
            const queryString = new URLSearchParams(params).toString();
            return API.request(`/query?${queryString}`);
        },

        async faultPointsPost(params) {
            return API.request('/query', {
                method: 'POST',
                body: JSON.stringify(params)
            });
        },

        async createFault(faultData) {
            return API.request('/query/create', {
                method: 'POST',
                body: JSON.stringify(faultData)
            });
        },

        async locateByPressure(pipeId, pressureReadings) {
            return API.request('/query/locate-by-pressure', {
                method: 'POST',
                body: JSON.stringify({ pipeId, pressureReadings })
            });
        }
    },

    bim: {
        async getAll() {
            return API.request('/bim');
        },

        async getById(id) {
            return API.request(`/bim/${id}`);
        },

        async upload(formData) {
            const url = `${Config.API_BASE_URL}/bim/upload`;
            const response = await fetch(url, {
                method: 'POST',
                body: formData
            });
            if (!response.ok) {
                throw new Error(`HTTP error! status: ${response.status}`);
            }
            return await response.json();
        },

        async updateTransform(id, transform) {
            return API.request(`/bim/${id}/transform`, {
                method: 'PUT',
                body: JSON.stringify(transform)
            });
        },

        async delete(id) {
            return API.request(`/bim/${id}`, {
                method: 'DELETE'
            });
        },

        async downloadUrl(id) {
            return `${Config.API_BASE_URL}/bim/${id}/download`;
        }
    }
};
