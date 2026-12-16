package morltal.being.tree;

import morltal.being.layer.LayerCategory;
import morltal.being.layer.LayerDef;
import morltal.being.layer.LayerKey;
import morltal.being.layer.LayerRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LayerTreeScannerTest {

    private static final String MALE = "{0} Macho";
    private static final String FEMALE = "{2} Femea";
    private static final String GENETIC = "[0] Genetic";
    private static final String TOPS = "[128] Roupas superiores";

    @Test
    void buildsOneDescriptorPerFolder() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + GENETIC + "/(2) Sombreamento/sombreamento_1.png",
                MALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png"));

        assertEquals(2, result.layers().size());
        assertTrue(result.problems().isEmpty());

        LayerDef body = result.layers().get(0).def();
        assertEquals(LayerCategory.BODY, body.key().category());
        assertEquals("male/000000-genetic/000002-sombreamento", body.key().path());
        assertEquals(2, body.order());
        assertEquals(List.of("sombreamento_1"), body.variants());

        LayerDef clothes = result.layers().get(1).def();
        assertEquals(LayerCategory.CLOTHES, clothes.key().category());
        assertEquals("male/000128-roupas-superiores/000002-camiseta", clothes.key().path());
    }

    @Test
    void everyLayerShipsAtSixtyFourOnly() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png"));

        LayerDef def = result.layers().get(0).def();
        assertEquals(LayerDef.uniform(def.key(), 2, morltal.being.layer.LayerTier.X64,
                morltal.being.layer.LayerTier.X64, List.of("camiseta_1")).availableTiers(),
                def.availableTiers());
    }

    @Test
    void categoryOrderBeatsSubLayerNumber() {
        // [128] (2) must draw after [0] (1024), because categories are walked in order.
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png",
                MALE + "/" + GENETIC + "/(1024) sobrancelha/sobrancelha_1.png"));

        LayerRegistry registry = LayerRegistry.of(result.defs());
        List<LayerDef> ordered = registry.ordered();
        assertEquals(2, ordered.size());
        assertEquals("000000-genetic", ordered.get(0).key().segmentAt(1));
        assertEquals("000128-roupas-superiores", ordered.get(1).key().segmentAt(1));
    }

    @Test
    void subLayerOrderIsNumericNotAlphabetical() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(16) Regata/regata_1.png",
                MALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png",
                MALE + "/" + TOPS + "/(128) Colete/colete_1.png"));

        List<LayerDef> ordered = LayerRegistry.of(result.defs()).ordered();
        assertEquals("000002-camiseta", ordered.get(0).key().segmentAt(2));
        assertEquals("000016-regata", ordered.get(1).key().segmentAt(2));
        assertEquals("000128-colete", ordered.get(2).key().segmentAt(2));
    }

    @Test
    void nonPowerOfTwoIsRejectedAndNamed() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/[3] Hats/(2) Cap/cap_1.png"));

        assertTrue(result.layers().isEmpty());
        assertEquals(1, result.problems().size());
        assertTrue(result.problems().get(0).contains("not a power of two"));
        assertTrue(result.problems().get(0).contains("cap_1.png"));
    }

    @Test
    void duplicateSiblingNumbersAreReportedAndMerged() {
        // Two folders claim [128] in the same gender. That is a pack bug, but the textures
        // inside the second one are still the author's work, so they are kept, not dropped.
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/[128] Tops/(2) Camiseta/camiseta_1.png",
                MALE + "/[128] Other tops/(4) Polo/polo_1.png"));

        assertEquals(2, result.layers().size());
        assertEquals(1, result.problems().size());
        assertTrue(result.problems().get(0).contains("share number 128"));
        // The first label wins, so both sub-layers live under the surviving path.
        for (LayerTreeScanner.Source source : result.layers()) {
            assertTrue(source.def().key().path().startsWith("male/000128-tops/"));
        }
    }

    @Test
    void subLayersNestAndTheChildDrawsAfterTheParent() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png",
                MALE + "/" + TOPS + "/(2) Camiseta/(4) Estampa/estampa_1.png"));

        assertEquals(2, result.layers().size());
        assertTrue(result.problems().isEmpty());

        LayerKey parent = LayerKey.of(LayerCategory.CLOTHES, "male/000128-roupas-superiores/000002-camiseta");
        LayerKey child = LayerKey.of(LayerCategory.CLOTHES,
                "male/000128-roupas-superiores/000002-camiseta/000004-estampa");

        List<LayerDef> ordered = LayerRegistry.of(result.defs()).ordered();
        assertEquals(parent, ordered.get(0).key());
        assertEquals(child, ordered.get(1).key());
        assertEquals(3, ordered.get(0).key().depth());
        assertEquals(4, ordered.get(1).key().depth());
    }

    @Test
    void aGroupingFolderWithNoTextureOfItsOwnIsNotALayer() {
        // (2) has no PNG, only a child does: (2) shapes the path but does not draw.
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(2) Camiseta/(4) Estampa/estampa_1.png"));

        assertEquals(1, result.layers().size());
        assertEquals("male/000128-roupas-superiores/000002-camiseta/000004-estampa",
                result.layers().get(0).def().key().path());
    }

    @Test
    void aNestedBodyLayerStaysInTheBodyCategory() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + GENETIC + "/(2) Sombreamento/(4) Contorno/contorno_1.png"));

        assertEquals(LayerCategory.BODY, result.layers().get(0).def().key().category());
    }

    @Test
    void aDeepNestKeepsItsFullPathInTheResourceKey() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(2) Camiseta/(4) Estampa/(8) Borda/borda_1.png"));

        LayerKey key = result.layers().get(0).def().key();
        assertEquals("male/000128-roupas-superiores/000002-camiseta/000004-estampa/000008-borda",
                key.path());
        // gender + category + three sub-layers
        assertEquals(5, key.depth());
    }

    @Test
    void badNumberDeepInANestIsStillRejected() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(2) Camiseta/(6) Estampa/estampa_1.png"));

        assertTrue(result.layers().isEmpty());
        assertTrue(result.problems().get(0).contains("not a power of two"));
    }

    @Test
    void sameNumberInDifferentGendersIsFine() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png",
                FEMALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png"));

        assertEquals(2, result.layers().size());
        assertTrue(result.problems().isEmpty());
        assertEquals("male/000128-roupas-superiores/000002-camiseta",
                result.layers().get(0).def().key().path());
        assertEquals("female/000128-roupas-superiores/000002-camiseta",
                result.layers().get(1).def().key().path());
    }

    @Test
    void variantsAreTheFilesInTheFolder() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png",
                MALE + "/" + TOPS + "/(2) Camiseta/camiseta_2.png"));

        LayerDef def = result.layers().get(0).def();
        assertEquals(List.of("camiseta_1", "camiseta_2"), def.variants());
    }

    @Test
    void unknownGenderNumberIsReported() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                "{8} Other/[0] Genetic/(2) Shade/shade_1.png"));

        assertTrue(result.layers().isEmpty());
        assertTrue(result.problems().get(0).contains("Unknown gender number 8"));
    }

    @Test
    void animationFramesAreReportedNotSilentlyDropped() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + GENETIC + "/(1024) sobrancelha/$0$/sobrancelha_1.png"));

        assertTrue(result.layers().isEmpty());
        assertTrue(result.problems().get(0).contains("Animation frames"));
    }

    @Test
    void normalizedTreeProducesTheSameDescriptorAsTheHumanTree() {
        String human = MALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png";
        String normalized = "male/000128-roupas-superiores/000002-camiseta/camiseta_1.png";

        LayerDef fromHuman = LayerTreeScanner.scanHuman(List.of(human)).layers().get(0).def();
        LayerDef fromNormalized =
                LayerTreeScanner.scanNormalized(List.of(normalized)).layers().get(0).def();

        assertEquals(fromHuman, fromNormalized);
    }

    @Test
    void sourceKeepsTheFileEachVariantCameFrom() {
        String file = MALE + "/" + TOPS + "/(2) Camiseta/camiseta_1.png";
        LayerTreeScanner.Source source = LayerTreeScanner.scanHuman(List.of(file)).layers().get(0);

        assertEquals(file, source.files().get("camiseta_1"));
    }

    @Test
    void nonPngFilesAreIgnored() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                MALE + "/" + TOPS + "/(2) Camiseta/readme.txt"));

        assertTrue(result.layers().isEmpty());
        assertTrue(result.problems().isEmpty());
    }

    @Test
    void emptyFolderTreeProducesNothing() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of());
        assertTrue(result.layers().isEmpty());
        assertFalse(result.defs().iterator().hasNext());
    }

    @Test
    void keyIsAlwaysLegalAsAResourcePath() {
        LayerTreeScanner.Result result = LayerTreeScanner.scanHuman(List.of(
                "{2} Femea/[32] Roupas inferiores/(2) Sutiã/sutia_1.png"));

        LayerKey key = result.layers().get(0).def().key();
        assertEquals("female/000032-roupas-inferiores/000002-sutia", key.path());
        assertTrue(key.path().matches("[a-z0-9_-]+(/[a-z0-9_-]+)*"));
    }
}
