package com.pipe3d.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pipe3d.entity.PipeNetwork;
import com.pipe3d.repository.PipeNetworkRepository;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Envelope;
import org.locationtech.jts.geom.LineString;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class TilesetService {

    private final PipeNetworkRepository pipeNetworkRepository;
    private final ObjectMapper objectMapper;

    private static final String TILESET_DIR = "uploads/tilesets/";
    private static final double[] LOD_DISTANCES = {5000, 2000, 500, 0};
    private static final double[] LOD_ERRORS = {500, 100, 20, 5};

    @Data
    public static class Tile {
        private String contentUri;
        private BoundingVolume boundingVolume;
        private double geometricError;
        private Refine refine;
        private List<Tile> children;
        private double[] transform;
    }

    @Data
    public static class BoundingVolume {
        private double[] region;
    }

    public enum Refine {
        ADD, REPLACE
    }

    @Data
    public static class TilesetRoot {
        private Asset asset;
        private double geometricError;
        private Tile root;
    }

    @Data
    public static class Asset {
        private String version;
        private String tilesetVersion;
    }

    @Data
    public static class PipeTileContent {
        private List<PipeFeature> features;
        private int lod;
        private String tileId;
    }

    @Data
    public static class PipeFeature {
        private String pipeCode;
        private String pipeType;
        private String color;
        private double[][] coordinates;
        private double width;
        private Map<String, Object> properties;
    }

    public TilesetRoot generateTileset() throws IOException {
        Files.createDirectories(Paths.get(TILESET_DIR));

        List<PipeNetwork> allPipes = pipeNetworkRepository.findAll();
        if (allPipes.isEmpty()) {
            log.warn("没有管线数据可生成3DTiles");
            return null;
        }

        Envelope globalBounds = calculateGlobalBounds(allPipes);
        TilesetRoot tileset = new TilesetRoot();

        Asset asset = new Asset();
        asset.setVersion("1.0");
        asset.setTilesetVersion("pipe3d-1.0");
        tileset.setAsset(asset);

        tileset.setGeometricError(1000);

        Tile root = buildTileHierarchy(allPipes, globalBounds, 0);
        tileset.setRoot(root);

        String tilesetPath = TILESET_DIR + "tileset.json";
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(new File(tilesetPath), tileset);

        log.info("3DTiles tileset已生成: {}", tilesetPath);
        return tileset;
    }

    private Tile buildTileHierarchy(List<PipeNetwork> pipes, Envelope bounds, int lodLevel) throws IOException {
        if (lodLevel >= LOD_DISTANCES.length || pipes.isEmpty()) {
            return null;
        }

        Tile tile = new Tile();

        BoundingVolume bv = new BoundingVolume();
        bv.setRegion(envelopeToCesiumRegion(bounds));
        tile.setBoundingVolume(bv);

        tile.setGeometricError(LOD_ERRORS[lodLevel]);
        tile.setRefine(Refine.REPLACE);

        String tileId = String.format("lod%d_%d_%d", lodLevel,
                (int) (bounds.getMinX() * 1000),
                (int) (bounds.getMinY() * 1000));

        String contentPath = "content/" + tileId + ".json";
        tile.setContentUri(contentPath);

        generateTileContent(pipes, contentPath, lodLevel, tileId);

        if (lodLevel < LOD_DISTANCES.length - 1 && pipes.size() > 10) {
            List<Envelope> quadrants = splitEnvelope(bounds);
            List<Tile> children = new ArrayList<>();

            for (Envelope quadrant : quadrants) {
                List<PipeNetwork> quadrantPipes = filterPipesByBounds(pipes, quadrant);
                if (!quadrantPipes.isEmpty()) {
                    Tile child = buildTileHierarchy(quadrantPipes, quadrant, lodLevel + 1);
                    if (child != null) {
                        children.add(child);
                    }
                }
            }

            if (!children.isEmpty()) {
                tile.setChildren(children);
            }
        }

        return tile;
    }

    private void generateTileContent(List<PipeNetwork> pipes, String contentPath, int lodLevel, String tileId) throws IOException {
        Path fullPath = Paths.get(TILESET_DIR, contentPath);
        Files.createDirectories(fullPath.getParent());

        PipeTileContent content = new PipeTileContent();
        content.setLod(lodLevel);
        content.setTileId(tileId);

        List<PipeFeature> features = new ArrayList<>();
        double simplificationTolerance = LOD_ERRORS[lodLevel] / 10;

        for (PipeNetwork pipe : pipes) {
            PipeFeature feature = convertPipeToFeature(pipe, simplificationTolerance, lodLevel);
            if (feature != null) {
                features.add(feature);
            }
        }

        if (lodLevel == 0 && features.size() > 50) {
            features = aggregatePipes(features);
        }

        content.setFeatures(features);
        objectMapper.writerWithDefaultPrettyPrinter().writeValue(fullPath.toFile(), content);

        log.debug("生成瓦片 {}: {} 条管线, LOD={}", tileId, features.size(), lodLevel);
    }

    private PipeFeature convertPipeToFeature(PipeNetwork pipe, double tolerance, int lodLevel) {
        if (pipe.getGeometry() == null) return null;

        PipeFeature feature = new PipeFeature();
        feature.setPipeCode(pipe.getPipeCode());
        feature.setPipeType(pipe.getPipeType());
        feature.setColor(getPipeColor(pipe.getPipeType()));
        feature.setWidth(getPipeWidth(pipe.getPipeType(), lodLevel));

        LineString line = pipe.getGeometry();
        Coordinate[] coords = line.getCoordinates();

        if (tolerance > 0 && coords.length > 2) {
            coords = simplifyCoordinates(coords, tolerance);
        }

        double[][] coordArray = new double[coords.length][];
        for (int i = 0; i < coords.length; i++) {
            Coordinate c = coords[i];
            coordArray[i] = new double[]{c.x, c.y, c.getZ()};
        }
        feature.setCoordinates(coordArray);

        Map<String, Object> props = new LinkedHashMap<>();
        props.put("id", pipe.getId());
        props.put("name", pipe.getPipeName());
        props.put("material", pipe.getMaterial());
        props.put("diameter", pipe.getDiameter());
        props.put("length", pipe.getLength());
        props.put("status", pipe.getStatus());
        feature.setProperties(props);

        return feature;
    }

    private Coordinate[] simplifyCoordinates(Coordinate[] coords, double tolerance) {
        if (coords.length <= 2) return coords;

        List<Coordinate> simplified = new ArrayList<>();
        simplified.add(coords[0]);

        Coordinate last = coords[0];
        for (int i = 1; i < coords.length - 1; i++) {
            double dist = coords[i].distance(last);
            if (dist > tolerance) {
                simplified.add(coords[i]);
                last = coords[i];
            }
        }

        simplified.add(coords[coords.length - 1]);
        return simplified.toArray(new Coordinate[0]);
    }

    private List<PipeFeature> aggregatePipes(List<PipeFeature> features) {
        Map<String, List<PipeFeature>> byType = new HashMap<>();
        for (PipeFeature f : features) {
            byType.computeIfAbsent(f.getPipeType(), k -> new ArrayList<>()).add(f);
        }

        List<PipeFeature> aggregated = new ArrayList<>();
        for (Map.Entry<String, List<PipeFeature>> entry : byType.entrySet()) {
            String type = entry.getKey();
            List<PipeFeature> typeFeatures = entry.getValue();

            if (typeFeatures.size() <= 10) {
                aggregated.addAll(typeFeatures);
                continue;
            }

            int step = Math.max(1, typeFeatures.size() / 10);
            for (int i = 0; i < typeFeatures.size(); i += step) {
                aggregated.add(typeFeatures.get(i));
            }
        }

        return aggregated;
    }

    private Envelope calculateGlobalBounds(List<PipeNetwork> pipes) {
        Envelope env = new Envelope();
        for (PipeNetwork pipe : pipes) {
            if (pipe.getGeometry() != null) {
                env.expandToInclude(pipe.getGeometry().getEnvelopeInternal());
            }
        }
        return env;
    }

    private List<Envelope> splitEnvelope(Envelope env) {
        double midX = (env.getMinX() + env.getMaxX()) / 2;
        double midY = (env.getMinY() + env.getMaxY()) / 2;

        return Arrays.asList(
                new Envelope(env.getMinX(), midX, env.getMinY(), midY),
                new Envelope(midX, env.getMaxX(), env.getMinY(), midY),
                new Envelope(env.getMinX(), midX, midY, env.getMaxY()),
                new Envelope(midX, env.getMaxX(), midY, env.getMaxY())
        );
    }

    private List<PipeNetwork> filterPipesByBounds(List<PipeNetwork> pipes, Envelope bounds) {
        List<PipeNetwork> filtered = new ArrayList<>();
        for (PipeNetwork pipe : pipes) {
            if (pipe.getGeometry() != null &&
                bounds.intersects(pipe.getGeometry().getEnvelopeInternal())) {
                filtered.add(pipe);
            }
        }
        return filtered;
    }

    private double[] envelopeToCesiumRegion(Envelope env) {
        return new double[]{
                Math.toRadians(env.getMinX()),
                Math.toRadians(env.getMinY()),
                Math.toRadians(env.getMaxX()),
                Math.toRadians(env.getMaxY()),
                -100,
                100
        };
    }

    private String getPipeColor(String pipeType) {
        return switch (pipeType) {
            case "WATER" -> "#2196F3";
            case "SEWER" -> "#795548";
            case "GAS" -> "#FF9800";
            case "ELECTRIC" -> "#9C27B0";
            case "TELECOM" -> "#4CAF50";
            case "HEATING" -> "#F44336";
            default -> "#9E9E9E";
        };
    }

    private double getPipeWidth(String pipeType, int lodLevel) {
        double baseWidth = switch (pipeType) {
            case "WATER", "SEWER", "HEATING" -> 5;
            case "GAS", "ELECTRIC", "TELECOM" -> 4;
            default -> 3;
        };
        return baseWidth * Math.max(1, 1 - lodLevel * 0.15);
    }

    public byte[] getTileContent(String path) throws IOException {
        Path filePath = Paths.get(TILESET_DIR, path);
        if (!Files.exists(filePath)) {
            throw new IOException("瓦片不存在: " + path);
        }
        return Files.readAllBytes(filePath);
    }

    public boolean tilesetExists() {
        return Files.exists(Paths.get(TILESET_DIR, "tileset.json"));
    }

    public void clearTileset() throws IOException {
        Path dir = Paths.get(TILESET_DIR);
        if (Files.exists(dir)) {
            Files.walk(dir)
                    .sorted(Comparator.reverseOrder())
                    .map(Path::toFile)
                    .forEach(File::delete);
        }
        log.info("3DTiles缓存已清除");
    }
}
