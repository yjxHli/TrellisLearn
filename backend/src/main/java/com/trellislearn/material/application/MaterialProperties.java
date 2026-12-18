package com.trellislearn.material.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "trellis")
public record MaterialProperties(Storage storage, Upload upload, Analysis analysis) {

    public record Storage(String root) {
    }

    public record Upload(long maxPngBytes, long maxMdBytes, int maxFilesPerRequest, long maxPngPixels,
                         String defaultInstruction) {
    }

    public record Analysis(boolean workerEnabled, long workerIntervalMs) {
    }
}
