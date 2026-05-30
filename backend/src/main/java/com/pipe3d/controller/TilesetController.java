package com.pipe3d.controller;

import com.pipe3d.service.TilesetService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/tileset")
@RequiredArgsConstructor
public class TilesetController {

    private final TilesetService tilesetService;

    @GetMapping(value = "/tileset.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> getTileset(@RequestParam(required = false) Boolean regenerate) throws IOException {
        if (Boolean.TRUE.equals(regenerate) || !tilesetService.tilesetExists()) {
            log.info("正在生成3DTiles...");
            tilesetService.generateTileset();
        }

        byte[] content = tilesetService.getTileContent("tileset.json");

        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "max-age=3600")
                .contentType(MediaType.APPLICATION_JSON)
                .body(content);
    }

    @GetMapping("/content/{filename:.+}")
    public ResponseEntity<byte[]> getTileContent(@PathVariable String filename) throws IOException {
        byte[] content = tilesetService.getTileContent("content/" + filename);

        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "max-age=86400")
                .contentType(MediaType.APPLICATION_JSON)
                .body(content);
    }

    @PostMapping("/regenerate")
    public ResponseEntity<Map<String, Object>> regenerateTileset() throws IOException {
        long startTime = System.currentTimeMillis();

        tilesetService.clearTileset();
        TilesetService.TilesetRoot tileset = tilesetService.generateTileset();

        long duration = System.currentTimeMillis() - startTime;

        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "3DTiles重新生成成功",
                "durationMs", duration,
                "geometricError", tileset != null ? tileset.getGeometricError() : 0
        ));
    }

    @DeleteMapping("/cache")
    public ResponseEntity<Map<String, Object>> clearCache() throws IOException {
        tilesetService.clearTileset();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "3DTiles缓存已清除"
        ));
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        return ResponseEntity.ok(Map.of(
                "tilesetExists", tilesetService.tilesetExists(),
                "tilesetUrl", "/api/tileset/tileset.json"
        ));
    }
}
