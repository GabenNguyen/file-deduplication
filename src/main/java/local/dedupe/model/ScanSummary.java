package local.dedupe.model;

public record ScanSummary(int collectedFileCount, int skippedFileCount, int scannedFileCount, int groupBySizeCount,
    int candidateGroupCount) {

}
