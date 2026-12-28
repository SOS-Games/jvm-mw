package io.github.jvmmw.render;

import io.github.jvmmw.esm.MapFog;
import io.github.jvmmw.save.CellStateRemainderSection;
import io.github.jvmmw.save.CellStateRemainders;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Decodes saved {@code FTEX} fog textures ({@code CellScalars},
 * Batch AV) into live {@link MapFog} alpha grids: a pure
 * rules-plus-decoder slice with no live {@code MapFog} mutation.
 *
 * <p>Wire shape ({@code fogstate.hpp:12-16}, {@code fogstate.cpp:75-80}
 * @ f4bec41): one {@code FTEX} is int32 tile X/Y plus the rest of
 * the subrecord as image bytes. {@code FogState::save} writes
 * {@code BOUN}/{@code ANGL}/{@code CNTR} for interior cells only
 * ({@code fogstate.cpp:91-99}) but loops {@code FTEX} for every
 * texture regardless ({@code fogstate.cpp:100-107}); interior
 * textures carry their segment {@code (x, y)}
 * ({@code localmap.cpp:158-161} @ f4bec41) while the single
 * exterior texture's tile is unused upstream, which reads
 * {@code mFogTextures.back()} for the exterior cell
 * ({@code localmap.cpp:274-275}).
 *
 * <p>Image format in the converted range: TGA only exists at
 * save format {@code <= MaxOldFogOfWarFormatVersion} (6,
 * {@code formatversion.hpp:13} @ f4bec41), where
 * {@code FogState::load} transcodes TGA to PNG in memory
 * ({@code fogstate.cpp:15-55, 82-83}). Above 6 the payload is
 * the PNG written by {@code MapSegment::saveFogOfWar}
 * ({@code localmap.cpp:665-683}) and {@code loadFogOfWar} reads
 * PNG only ({@code localmap.cpp:634}). The JVM converter accepts
 * formats 31..37 only ({@code OmwSaveConverter.java}
 * {@code MIN/MAX_SUPPORTED_FORMAT_VERSION}), all above 6, so
 * {@code FTEX} bytes reaching {@link CellStateRemainders.CellScalars}
 * are PNG; anything else (including a stray TGA) is malformed
 * here and fails open to null.
 *
 * <p>Orientation: save flips the live image vertically before
 * writing PNG ({@code localmap.cpp:673}) and load flips again
 * after reading ({@code localmap.cpp:651}), so a decoded PNG row
 * order is the reverse of the live grid. {@code MapFog} row 0 is
 * the segment's north edge ({@code texV 0} at {@code nY 0},
 * {@code localmap.cpp:442, 464-468}); the decoder therefore
 * mirrors rows, which also mirrors upstream's
 * {@code flipVertical} in data-row space.
 */
public final class FogTextureDecoder {

    private static final byte[] PNG_MAGIC = {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };

    private FogTextureDecoder() {
    }

    /**
     * Decodes one {@code FTEX} payload to a
     * {@code MapFog.FOG_RESOLUTION}-squared alpha grid
     * ({@code texV * 32 + texU}, row 0 north), or null when the
     * payload is absent, not PNG, undecodable, or not exactly
     * 32x32. Upstream allocates the fog image at
     * {@code sFogOfWarResolution} squared ({@code localmap.cpp:615})
     * and paints it with that fixed stride, so any other size is
     * not a fog texture this decoder can place. Pixels without
     * an alpha channel read as fully fogged (255), matching the
     * fresh grid {@code initFogOfWar} fills with
     * {@code 0xff000000} ({@code localmap.cpp:618}).
     *
     * <p>Fail-open counterpart upstream: an empty payload falls
     * back to a fresh fog grid ({@code localmap.cpp:628-632})
     * and a failed PNG read leaves the segment to re-initialise
     * ({@code localmap.cpp:643-648, 425-426}). Here those cases
     * are null, so the integrator simply leaves the live fog
     * untouched (or lets {@code MapFog} paint a fresh grid).
     */
    public static byte[] decodeAlpha(byte[] imageData) {
        if (imageData == null || imageData.length < PNG_MAGIC.length) {
            return null;
        }
        for (int i = 0; i < PNG_MAGIC.length; i++) {
            if (imageData[i] != PNG_MAGIC[i]) {
                return null;
            }
        }
        BufferedImage image;
        try {
            image = ImageIO.read(new ByteArrayInputStream(imageData));
        } catch (Exception e) {
            return null;
        }
        if (image == null || image.getWidth() != MapFog.FOG_RESOLUTION
                || image.getHeight() != MapFog.FOG_RESOLUTION) {
            return null;
        }
        byte[] alpha = new byte[MapFog.FOG_TEXELS];
        for (int texV = 0; texV < MapFog.FOG_RESOLUTION; texV++) {
            int srcY = MapFog.FOG_RESOLUTION - 1 - texV;
            for (int texU = 0; texU < MapFog.FOG_RESOLUTION; texU++) {
                int argb = image.getRGB(texU, srcY);
                alpha[texV * MapFog.FOG_RESOLUTION + texU] = (byte) (argb >>> 24);
            }
        }
        return alpha;
    }

    /** {@link #decodeAlpha(byte[])} for one saved fog texture. */
    public static byte[] decodeAlpha(CellStateRemainders.FogTexture texture) {
        return texture == null ? null : decodeAlpha(texture.imageData());
    }

    /**
     * One exterior cell's decoded fog: the grid parsed from the
     * {@code "E:x,y"} cell key plus the live alpha grid
     * ({@link MapFog#FOG_TEXELS} texels). The alpha array is copied
     * on the way in and out so no caller can alias the decoder's
     * grid.
     */
    public record ExteriorState(int gridX, int gridY, byte[] alpha) {

        public ExteriorState {
            alpha = alpha == null ? new byte[0] : alpha.clone();
        }

        @Override
        public byte[] alpha() {
            return alpha.clone();
        }
    }

    /**
     * Builds the saved exterior fog state for one cell's scalars,
     * or null fail-open when there is nothing decodable to feed
     * {@code MapFog}: gated off by {@link
     * CellStateRemainderSection#fogPresent}, not an exterior
     * {@code "E:<x>,<y>"} key (unparseable grids included), no
     * textures, or the texture upstream reads does not decode.
     * Exterior save writes exactly one {@code FTEX} whose tile is
     * unused ({@code fogstate.cpp:100-107} @ f4bec41) and the
     * exterior segment loads {@code mFogTextures.back()}
     * ({@code localmap.cpp:274-275} @ f4bec41), so only the last
     * texture is consulted here -- an earlier decodable texture
     * never substitutes for a bad last one, mirroring upstream.
     * BOUN/ANGL/CNTR are interior-only subs
     * ({@code fogstate.cpp:91-99}) and play no part.
     *
     * <p>Integrator seam: at snapshot apply, when {@code
     * fogPresent(scalars)} reads true, merge the state into the
     * live snapshot's exterior map, e.g.
     * <pre>{@code
     * FogTextureDecoder.ExteriorState ext = FogTextureDecoder.decodeExterior(scalars);
     * if (ext != null) {
     *     MapFog.Snapshot snap = mapFog.snapshot();
     *     Map<Long, byte[]> exterior = new HashMap<>(snap.exteriorFog());
     *     exterior.put(MapFog.packCell(ext.gridX(), ext.gridY()), ext.alpha());
     *     mapFog.restore(new MapFog.Snapshot(
     *         snap.explored(), exterior, snap.interiorFogs()));
     * }
     * }</pre>
     * Next to the interior merge loop at snapshot apply. When this
     * returns null the live exterior fog is untouched.
     */
    public static ExteriorState decodeExterior(CellStateRemainders.CellScalars scalars) {
        if (scalars == null || !CellStateRemainderSection.fogPresent(scalars)) {
            return null;
        }
        String cellKey = scalars.cellKey();
        if (cellKey == null || !cellKey.startsWith("E:") || cellKey.length() == 2) {
            return null;
        }
        String[] parts = cellKey.substring(2).split(",", -1);
        if (parts.length != 2) {
            return null;
        }
        int gridX;
        int gridY;
        try {
            gridX = Integer.parseInt(parts[0].trim());
            gridY = Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException unparseable) {
            return null;
        }
        List<CellStateRemainders.FogTexture> textures = scalars.fogTextures();
        if (textures.isEmpty()) {
            return null;
        }
        byte[] alpha = decodeAlpha(textures.get(textures.size() - 1));
        if (alpha == null) {
            return null;
        }
        return new ExteriorState(gridX, gridY, alpha);
    }

    /**
     * Builds the saved interior fog state for one cell's scalars,
     * or null fail-open when there is nothing decodable to feed
     * {@code MapFog}: gated off by
     * {@link CellStateRemainderSection#fogPresent} (the
     * {@code HFOW} gate upstream applies before {@code readFog},
     * {@code worldmodel.cpp:514-515} @ f4bec41), not an interior
     * {@code "I:<name>"} key, {@code BOUN} absent or non-finite
     * or degenerate, or no texture decodes. A malformed texture
     * is skipped per segment, mirroring upstream, where a failed
     * segment read re-initialises only that segment
     * ({@code localmap.cpp:415-426}); duplicate segment textures
     * keep the first, mirroring upstream's first-match
     * {@code find_if} ({@code localmap.cpp:415-418}).
     *
     * <p>Layout fields follow {@code FogState::load}
     * ({@code fogstate.cpp:61-68}): {@code BOUN} verbatim,
     * {@code ANGL} verbatim (0 when the sub is absent),
     * {@code CNTR} verbatim, or the bounds midpoint when
     * {@code CNTR} is absent. Saved bounds are already padded
     * and rotation-expanded upstream
     * ({@code localmap.cpp:330-340, 349-386}), so they are
     * carried verbatim into {@link MapFog.InteriorState} for
     * {@code MapFog.restore} rather than fed to
     * {@code MapFog.setInteriorLayout}, which would pad again.
     *
     * <p>Integrator seam (not wired here): at snapshot apply,
     * when {@code fogPresent(scalars)} reads true, decode and
     * merge the state into the live snapshot, e.g.
     * <pre>{@code
     * MapFog.InteriorState fog = FogTextureDecoder.decodeInterior(scalars);
     * if (fog != null) {
     *     MapFog.Snapshot snap = mapFog.snapshot();
     *     List<MapFog.InteriorState> merged = new ArrayList<>(snap.interiorFogs());
     *     merged.removeIf(s -> s.cellId().equalsIgnoreCase(fog.cellId()));
     *     merged.add(fog);
     *     mapFog.restore(new MapFog.Snapshot(
     *         snap.explored(), snap.exteriorFog(), merged));
     * }
     * }</pre>
     * then call {@code setInteriorLayout} with the live cell's
     * unpadded bounds and north angle as today; {@code MapFog}
     * keeps the restored fog only when angle and bounds are
     * still compatible. When this returns null the live fog is
     * untouched, exactly as a native-only save behaves.
     * Exterior fog is not interior state: {@link #decodeExterior}
     * decodes the cell's last texture as that grid cell's
     * exterior alpha.
     */
    public static MapFog.InteriorState decodeInterior(CellStateRemainders.CellScalars scalars) {
        if (scalars == null || !CellStateRemainderSection.fogPresent(scalars)) {
            return null;
        }
        String cellKey = scalars.cellKey();
        if (cellKey == null || !cellKey.startsWith("I:") || cellKey.length() == 2) {
            return null;
        }
        if (!scalars.hasBounds()) {
            return null;
        }
        float minX = scalars.boundsMinX();
        float minY = scalars.boundsMinY();
        float maxX = scalars.boundsMaxX();
        float maxY = scalars.boundsMaxY();
        float angle = scalars.hasNorthMarkerAngle() ? scalars.northMarkerAngle() : 0f;
        if (!Float.isFinite(minX) || !Float.isFinite(minY) || !Float.isFinite(maxX)
                || !Float.isFinite(maxY) || !Float.isFinite(angle)
                || !(minX < maxX) || !(minY < maxY)) {
            return null;
        }
        float centerX;
        float centerY;
        if (scalars.hasCenter()) {
            centerX = scalars.centerX();
            centerY = scalars.centerY();
            if (!Float.isFinite(centerX) || !Float.isFinite(centerY)) {
                return null;
            }
        } else {
            centerX = (minX + maxX) / 2f;
            centerY = (minY + maxY) / 2f;
        }
        List<MapFog.SegFog> segments = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (CellStateRemainders.FogTexture texture : scalars.fogTextures()) {
            if (texture == null || texture.x() < 0 || texture.y() < 0) {
                continue;
            }
            if (!seen.add(MapFog.packCell(texture.x(), texture.y()))) {
                continue;
            }
            byte[] alpha = decodeAlpha(texture);
            if (alpha == null) {
                continue;
            }
            segments.add(new MapFog.SegFog(texture.x(), texture.y(), alpha));
        }
        if (segments.isEmpty()) {
            return null;
        }
        return new MapFog.InteriorState(cellKey.substring(2), angle,
                minX, minY, maxX, maxY, centerX, centerY, List.copyOf(segments));
    }
}
