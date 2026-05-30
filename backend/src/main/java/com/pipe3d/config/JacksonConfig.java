package com.pipe3d.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import org.locationtech.jts.geom.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class JacksonConfig {

    @Bean
    public ObjectMapper objectMapper(Jackson2ObjectMapperBuilder builder) {
        ObjectMapper objectMapper = builder.createXmlMapper(false).build();

        objectMapper.registerModule(createGeoJsonModule());

        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        return objectMapper;
    }

    private SimpleModule createGeoJsonModule() {
        SimpleModule module = new SimpleModule("GeoJsonModule");

        module.addSerializer(Point.class, new GeoJsonGeometrySerializer<>());
        module.addSerializer(LineString.class, new GeoJsonGeometrySerializer<>());
        module.addSerializer(Polygon.class, new GeoJsonGeometrySerializer<>());
        module.addSerializer(MultiPoint.class, new GeoJsonGeometrySerializer<>());
        module.addSerializer(MultiLineString.class, new GeoJsonGeometrySerializer<>());
        module.addSerializer(MultiPolygon.class, new GeoJsonGeometrySerializer<>());

        return module;
    }

    static class GeoJsonGeometrySerializer<T extends Geometry> extends StdSerializer<T> {

        private static final int WGS84_SRID = 4326;

        public GeoJsonGeometrySerializer() {
            this(null);
        }

        public GeoJsonGeometrySerializer(Class<T> t) {
            super(t);
        }

        @Override
        public void serialize(T value, JsonGenerator gen, SerializerProvider provider) throws IOException {
            Map<String, Object> geoJson = new LinkedHashMap<>();

            geoJson.put("type", value.getGeometryType());

            if (value.getSRID() == WGS84_SRID || value.getSRID() == 0) {
                Map<String, Object> crs = new LinkedHashMap<>();
                Map<String, Object> properties = new LinkedHashMap<>();
                properties.put("name", "urn:ogc:def:crs:EPSG::4326");
                crs.put("type", "name");
                crs.put("properties", properties);
                geoJson.put("crs", crs);
            }

            if (value instanceof Point point) {
                geoJson.put("coordinates", serializeCoordinate(point.getCoordinate()));
            } else if (value instanceof LineString lineString) {
                geoJson.put("coordinates", serializeCoordinates(lineString.getCoordinates()));
            } else if (value instanceof Polygon polygon) {
                geoJson.put("coordinates", serializePolygon(polygon));
            } else if (value instanceof MultiPoint multiPoint) {
                geoJson.put("coordinates", serializeCoordinates(multiPoint.getCoordinates()));
            } else if (value instanceof MultiLineString multiLineString) {
                Object[] rings = new Object[multiLineString.getNumGeometries()];
                for (int i = 0; i < multiLineString.getNumGeometries(); i++) {
                    rings[i] = serializeCoordinates(multiLineString.getGeometryN(i).getCoordinates());
                }
                geoJson.put("coordinates", rings);
            } else if (value instanceof MultiPolygon multiPolygon) {
                Object[] polygons = new Object[multiPolygon.getNumGeometries()];
                for (int i = 0; i < multiPolygon.getNumGeometries(); i++) {
                    polygons[i] = serializePolygon((Polygon) multiPolygon.getGeometryN(i));
                }
                geoJson.put("coordinates", polygons);
            }

            gen.writeObject(geoJson);
        }

        private Object serializeCoordinate(Coordinate coord) {
            if (Double.isNaN(coord.getZ())) {
                return new double[]{coord.x, coord.y};
            }
            return new double[]{coord.x, coord.y, coord.getZ()};
        }

        private Object[][] serializeCoordinates(Coordinate[] coords) {
            Object[][] result = new Object[coords.length][];
            for (int i = 0; i < coords.length; i++) {
                if (Double.isNaN(coords[i].getZ())) {
                    result[i] = new double[]{coords[i].x, coords[i].y};
                } else {
                    result[i] = new double[]{coords[i].x, coords[i].y, coords[i].getZ()};
                }
            }
            return result;
        }

        private Object[][] serializePolygon(Polygon polygon) {
            Object[][] result = new Object[1 + polygon.getNumInteriorRing()][];
            result[0] = serializeCoordinateArray(polygon.getExteriorRing().getCoordinates());
            for (int i = 0; i < polygon.getNumInteriorRing(); i++) {
                result[i + 1] = serializeCoordinateArray(polygon.getInteriorRingN(i).getCoordinates());
            }
            return result;
        }

        private Object[] serializeCoordinateArray(Coordinate[] coords) {
            Object[] result = new Object[coords.length];
            for (int i = 0; i < coords.length; i++) {
                if (Double.isNaN(coords[i].getZ())) {
                    result[i] = new double[]{coords[i].x, coords[i].y};
                } else {
                    result[i] = new double[]{coords[i].x, coords[i].y, coords[i].getZ()};
                }
            }
            return result;
        }
    }

    @Bean
    public CorsFilter corsFilter() {
        CorsConfiguration config = new CorsConfiguration();
        config.addAllowedOriginPattern("*");
        config.addAllowedHeader("*");
        config.addAllowedMethod("*");
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return new CorsFilter(source);
    }
}
