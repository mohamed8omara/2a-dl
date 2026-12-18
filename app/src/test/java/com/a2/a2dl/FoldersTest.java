package com.a2.a2dl;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** A folder per kind of file, only when the user asks for it. */
public class FoldersTest {

    @Test
    public void mapsEachKindToItsFolder() {
        assertEquals(Folders.VIDEO, Folders.forMime("video/mp4"));
        assertEquals(Folders.AUDIO, Folders.forMime("audio/mpeg"));
        assertEquals(Folders.IMAGE, Folders.forMime("image/jpeg"));
        assertEquals(Folders.OTHER, Folders.forMime("application/pdf"));
        assertEquals(Folders.OTHER, Folders.forMime(null));
    }
}
