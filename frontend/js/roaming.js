class PipeRoaming {
    constructor(viewer) {
        this.viewer = viewer;
        this.isRoaming = false;
        this.roamingType = null;
        this.currentPath = [];
        this.currentIndex = 0;
        this.speed = 50;
        this.roamingInterval = null;
        this.cameraHeight = 3;
    }

    startFirstPersonRoaming() {
        if (this.isRoaming) {
            this.stopRoaming();
            return;
        }

        this.isRoaming = true;
        this.roamingType = 'firstPerson';

        const canvas = this.viewer.canvas;
        canvas.style.cursor = 'grab';

        const flags = {
            looking: false,
            moveForward: false,
            moveBackward: false,
            moveUp: false,
            moveDown: false,
            moveLeft: false,
            moveRight: false
        };

        let mousePosition = null;

        const getFlagForKeyCode = (keyCode) => {
            switch (keyCode) {
                case 'KeyW': return 'moveForward';
                case 'KeyS': return 'moveBackward';
                case 'KeyA': return 'moveLeft';
                case 'KeyD': return 'moveRight';
                case 'KeyQ': return 'moveUp';
                case 'KeyE': return 'moveDown';
                default: return undefined;
            }
        };

        this.keydownHandler = (e) => {
            const flagName = getFlagForKeyCode(e.code);
            if (flagName) flags[flagName] = true;
        };

        this.keyupHandler = (e) => {
            const flagName = getFlagForKeyCode(e.code);
            if (flagName) flags[flagName] = false;
        };

        this.mousedownHandler = (e) => {
            if (e.button === 0) {
                flags.looking = true;
                canvas.style.cursor = 'grabbing';
            }
        };

        this.mouseupHandler = (e) => {
            if (e.button === 0) {
                flags.looking = false;
                canvas.style.cursor = 'grab';
            }
        };

        this.mousemoveHandler = (e) => {
            if (!flags.looking) return;
            const width = canvas.clientWidth;
            const height = canvas.clientHeight;

            const x = e.clientX;
            const y = e.clientY;

            if (mousePosition) {
                const deltaX = (x - mousePosition.x) / width;
                const deltaY = (y - mousePosition.y) / height;

                this.viewer.camera.lookRight(deltaX * -2.0);
                this.viewer.camera.lookUp(deltaY * 2.0);
            }

            mousePosition = { x, y };
        };

        document.addEventListener('keydown', this.keydownHandler);
        document.addEventListener('keyup', this.keyupHandler);
        canvas.addEventListener('mousedown', this.mousedownHandler);
        canvas.addEventListener('mouseup', this.mouseupHandler);
        canvas.addEventListener('mousemove', this.mousemoveHandler);
        canvas.addEventListener('mouseleave', this.mouseupHandler);

        this.roamingInterval = setInterval(() => {
            const camera = this.viewer.camera;
            const moveRate = this.speed;

            if (flags.moveForward) camera.moveForward(moveRate * 0.1);
            if (flags.moveBackward) camera.moveBackward(moveRate * 0.1);
            if (flags.moveLeft) camera.moveLeft(moveRate * 0.1);
            if (flags.moveRight) camera.moveRight(moveRate * 0.1);
            if (flags.moveUp) camera.moveUp(moveRate * 0.05);
            if (flags.moveDown) camera.moveDown(moveRate * 0.05);
        }, 16);

        console.log('第一人称漫游已启动，使用 WASD 移动，QE 升降，鼠标拖动转向');
    }

    startPathRoaming(pathPoints, options = {}) {
        if (this.isRoaming) {
            this.stopRoaming();
        }

        if (!pathPoints || pathPoints.length < 2) {
            console.error('路径点至少需要2个');
            return;
        }

        this.isRoaming = true;
        this.roamingType = 'path';
        this.currentPath = pathPoints;
        this.currentIndex = 0;
        this.speed = options.speed || 30;
        this.cameraHeight = options.height || 5;

        this.flyToNextPoint();
        console.log('沿路径漫游已启动');
    }

    flyToNextPoint() {
        if (!this.isRoaming || this.roamingType !== 'path') return;

        if (this.currentIndex >= this.currentPath.length - 1) {
            console.log('路径漫游完成');
            this.stopRoaming();
            return;
        }

        const startPoint = this.currentPath[this.currentIndex];
        const endPoint = this.currentPath[this.currentIndex + 1];

        const start = Cesium.Cartesian3.fromDegrees(
            startPoint[0], startPoint[1], (startPoint[2] || 0) + this.cameraHeight
        );
        const end = Cesium.Cartesian3.fromDegrees(
            endPoint[0], endPoint[1], (endPoint[2] || 0) + this.cameraHeight
        );

        const distance = Cesium.Cartesian3.distance(start, end);
        const duration = Math.max(distance / this.speed, 1);

        const direction = Cesium.Cartesian3.normalize(
            Cesium.Cartesian3.subtract(end, start, new Cesium.Cartesian3()),
            new Cesium.Cartesian3()
        );

        this.viewer.camera.flyTo({
            destination: end,
            orientation: {
                direction: direction,
                up: Cesium.Cartesian3.UNIT_Z
            },
            duration: duration,
            complete: () => {
                this.currentIndex++;
                setTimeout(() => this.flyToNextPoint(), 100);
            },
            cancel: () => {
                if (this.isRoaming && this.roamingType === 'path') {
                    this.stopRoaming();
                }
            }
        });
    }

    startPipeRoaming(pipeEntity) {
        if (!pipeEntity || !pipeEntity.polyline) {
            console.error('无效的管道实体');
            return;
        }

        const positions = pipeEntity.polyline.positions.getValue();
        const pathPoints = positions.map(pos => {
            const cartographic = Cesium.Cartographic.fromCartesian(pos);
            return [
                Cesium.Math.toDegrees(cartographic.longitude),
                Cesium.Math.toDegrees(cartographic.latitude),
                cartographic.height
            ];
        });

        this.startPathRoaming(pathPoints, {
            speed: 20,
            height: 2
        });
    }

    stopRoaming() {
        this.isRoaming = false;
        this.roamingType = null;

        if (this.roamingInterval) {
            clearInterval(this.roamingInterval);
            this.roamingInterval = null;
        }

        const canvas = this.viewer.canvas;
        if (canvas) {
            canvas.style.cursor = 'default';
        }

        if (this.keydownHandler) {
            document.removeEventListener('keydown', this.keydownHandler);
            document.removeEventListener('keyup', this.keyupHandler);
            this.keydownHandler = null;
            this.keyupHandler = null;
        }

        if (canvas && this.mousedownHandler) {
            canvas.removeEventListener('mousedown', this.mousedownHandler);
            canvas.removeEventListener('mouseup', this.mouseupHandler);
            canvas.removeEventListener('mousemove', this.mousemoveHandler);
            canvas.removeEventListener('mouseleave', this.mouseupHandler);
            this.mousedownHandler = null;
            this.mouseupHandler = null;
            this.mousemoveHandler = null;
        }

        this.currentPath = [];
        this.currentIndex = 0;

        console.log('漫游已停止');
    }

    setSpeed(speed) {
        this.speed = Math.max(1, Math.min(200, speed));
        console.log(`漫游速度已设置为: ${this.speed} m/s`);
    }

    setCameraHeight(height) {
        this.cameraHeight = Math.max(0, height);
    }

    getStatus() {
        return {
            isRoaming: this.isRoaming,
            roamingType: this.roamingType,
            speed: this.speed,
            currentIndex: this.currentIndex,
            totalPoints: this.currentPath.length
        };
    }
}
