package local.dedupe.model;

import java.nio.file.Path;

// information of the file that we scan through
public record FileEntry(Path relativePath, long fileSize, long modifiedTimeMillis) {

}
