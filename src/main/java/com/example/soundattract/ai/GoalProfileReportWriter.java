package com.example.soundattract.ai;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.example.soundattract.platform.fml.loading.FMLPaths;
import net.minecraft.Util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.CompletableFuture;

public final class GoalProfileReportWriter {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private GoalProfileReportWriter() {}

    public static CompletableFuture<ReportFiles> write(GoalProfiler.ProfileReport report) {
        return CompletableFuture.supplyAsync(() -> writeNow(report), Util.ioPool());
    }

    private static ReportFiles writeNow(GoalProfiler.ProfileReport report) {
        try {
            Path directory = FMLPaths.CONFIGDIR.get().resolve("soundattract/goal-diagnostics");
            Files.createDirectories(directory);
            String stamp = LocalDateTime.now().format(STAMP);
            Path jsonPath = directory.resolve("goal-profile-" + stamp + ".json");
            Path htmlPath = directory.resolve("goal-profile-" + stamp + ".html");
            String json = GSON.toJson(report);
            if (json.length() > 8_000_000) throw new IOException("Profile report exceeded the 8 MB safety limit");
            Files.writeString(jsonPath, json, StandardCharsets.UTF_8);
            String template;
            try (InputStream input = GoalProfileReportWriter.class.getResourceAsStream("/assets/soundattract/goal-report-template.html")) {
                if (input == null) throw new IOException("Bundled goal report template was not found");
                template = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
            String embeddedJson = json.replace("</", "<\\/");
            Files.writeString(htmlPath, template.replace("__GOAL_PROFILE_JSON__", embeddedJson), StandardCharsets.UTF_8);
            return new ReportFiles(htmlPath, jsonPath, report.metrics().size(), report.events().size());
        } catch (IOException e) {
            throw new java.util.concurrent.CompletionException(e);
        }
    }

    public record ReportFiles(Path htmlPath, Path jsonPath, int metricRows, int events) {}
}
