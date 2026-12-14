package io.github.jvmmw.audio;

import java.util.List;

/**
 * Lists every audio file visible through the VFS, as lowercase VFS paths
 * such as {@code music/explore/mx_explore_1.mp3}. Production code uses
 * {@link VfsFileLister}; tests supply a fake list so region mapping can be
 * checked with no game data and no sound device.
 */
public interface AudioFileLister {
    /** All known audio VFS paths, normalized to lowercase with forward slashes. May be empty. */
    List<String> listAudioPaths();
}
