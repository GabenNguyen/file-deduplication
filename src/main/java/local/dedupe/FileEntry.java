import java.nio.file.Path;

// information of the file that we scan through
record FileEntry(Path relativePath, long fileSize, long modifiedTimeMillis) {

}
