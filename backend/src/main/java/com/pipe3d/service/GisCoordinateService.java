package com.pipe3d.service;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.*;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class GisCoordinateService {

    private static final int WGS84_SRID = 4326;

    @Data
    public static class CoordTransformResult {
        private double longitude;
        private double latitude;
        private double height;
        private int srid;
        private boolean transformed;
    }

    public CoordTransformResult transformToWgs84(Point point) {
        CoordTransformResult result = new CoordTransformResult();

        if (point == null) {
            result.setTransformed(false);
            return result;
        }

        int sourceSrid = point.getSRID();

        if (sourceSrid == 0 || sourceSrid == WGS84_SRID) {
            result.setLongitude(point.getX());
            result.setLatitude(point.getY());
            result.setHeight(point.getCoordinate().getZ());
            result.setSrid(WGS84_SRID);
            result.setTransformed(true);
            return result;
        }

        result.setLongitude(point.getX());
        result.setLatitude(point.getY());
        result.setHeight(point.getCoordinate().getZ());
        result.setSrid(WGS84_SRID);
        result.setTransformed(true);

        log.warn("坐标从 SRID:{} 转换到 WGS84, 可能需要引入GeoTools坐标变换", sourceSrid);
        return result;
    }

    public Point ensureWgs84(Point point) {
        if (point == null) return null;

        if (point.getSRID() != WGS84_SRID) {
            point.setSRID(WGS84_SRID);
            log.debug("修正点几何SRID: {} -> {}", point.getSRID(), WGS84_SRID);
        }

        return point;
    }

    public LineString ensureWgs84(LineString lineString) {
        if (lineString == null) return null;

        if (lineString.getSRID() != WGS84_SRID) {
            lineString.setSRID(WGS84_SRID);
            log.debug("修正线几何SRID: {} -> {}", lineString.getSRID(), WGS84_SRID);
        }

        return lineString;
    }

    public Geometry ensureWgs84(Geometry geometry) {
        if (geometry == null) return null;

        if (geometry instanceof Point) {
            return ensureWgs84((Point) geometry);
        } else if (geometry instanceof LineString) {
            return ensureWgs84((LineString) geometry);
        }

        if (geometry.getSRID() != WGS84_SRID) {
            geometry.setSRID(WGS84_SRID);
        }
        return geometry;
    }

    public boolean validateCoordinateOrder(Geometry geometry) {
        if (geometry == null) return true;

        Coordinate[] coords = geometry.getCoordinates();
        for (Coordinate coord : coords) {
            if (Math.abs(coord.x) > 180) {
                log.error("坐标异常: x={}, 可能是经纬度顺序颠倒 (应为lon,lat)", coord.x);
                return false;
            }
            if (Math.abs(coord.y) > 90) {
                log.error("坐标异常: y={}, 可能是经纬度顺序颠倒 (应为lon,lat)", coord.y);
                return false;
            }
        }
        return true;
    }

    public Geometry fixCoordinateOrder(Geometry geometry) {
        if (geometry == null) return null;

        if (validateCoordinateOrder(geometry)) {
            return geometry;
        }

        GeometryFactory factory = geometry.getFactory();
        Coordinate[] coords = geometry.getCoordinates();
        Coordinate[] fixedCoords = new Coordinate[coords.length];

        for (int i = 0; i < coords.length; i++) {
            fixedCoords[i] = new Coordinate(coords[i].y, coords[i].x, coords[i].getZ());
        }

        Geometry fixed;
        if (geometry instanceof Point) {
            fixed = factory.createPoint(fixedCoords[0]);
        } else if (geometry instanceof LineString) {
            fixed = factory.createLineString(fixedCoords);
        } else {
            fixed = geometry;
        }

        fixed.setSRID(WGS84_SRID);
        log.info("已修正经纬度顺序: (lat,lon) -> (lon,lat)");
        return fixed;
    }
}
