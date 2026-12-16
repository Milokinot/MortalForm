package morltal.being.custom;

import morltal.being.layer.LayerCategory;
import morltal.being.layer.LayerDef;
import morltal.being.layer.LayerKey;
import morltal.being.layer.LayerRegistry;
import morltal.being.layer.LayerTier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GenderFilterTest {

    private static LayerDef def(LayerCategory category, String path, int order) {
        return LayerDef.uniform(LayerKey.of(category, path), order, LayerTier.X64, LayerTier.X64,
                List.of("01"));
    }

    @Test
    void maleClothesAreOnlyForMales() {
        LayerDef shirt = def(LayerCategory.CLOTHES, "male/shirt", 0);

        assertTrue(GenderFilter.appliesTo(shirt, Gender.MALE));
        assertFalse(GenderFilter.appliesTo(shirt, Gender.FEMALE));
    }

    @Test
    void femaleClothesAreOnlyForFemales() {
        LayerDef dress = def(LayerCategory.CLOTHES, "female/dress", 0);

        assertFalse(GenderFilter.appliesTo(dress, Gender.MALE));
        assertTrue(GenderFilter.appliesTo(dress, Gender.FEMALE));
    }

    @Test
    void unmarkedClothesAreUnisex() {
        LayerDef coat = def(LayerCategory.CLOTHES, "coat", 0);

        assertTrue(GenderFilter.appliesTo(coat, Gender.MALE));
        assertTrue(GenderFilter.appliesTo(coat, Gender.FEMALE));
    }

    @Test
    void onlyClothesAreFiltered() {
        assertFalse(GenderFilter.appliesTo(def(LayerCategory.BODY, "torso", 0), Gender.MALE));
        assertFalse(GenderFilter.appliesTo(def(LayerCategory.GENDER, "chest/upper", 0), Gender.FEMALE));
    }

    @Test
    void selectionKeepsRegistryOrder() {
        LayerRegistry registry = LayerRegistry.of(List.of(
                def(LayerCategory.CLOTHES, "male/shirt", 5),
                def(LayerCategory.CLOTHES, "male/boots", 1),
                def(LayerCategory.CLOTHES, "female/dress", 0)));

        List<LayerDef> male = GenderFilter.clothesFor(registry, Gender.MALE);

        assertEquals(List.of("male/boots", "male/shirt"),
                male.stream().map(d -> d.key().path()).toList());
    }

    @Test
    void femaleSelectionExcludesMaleGarments() {
        LayerRegistry registry = LayerRegistry.of(List.of(
                def(LayerCategory.CLOTHES, "male/shirt", 0),
                def(LayerCategory.CLOTHES, "female/dress", 0),
                def(LayerCategory.CLOTHES, "coat", 0)));

        List<String> paths = GenderFilter.clothesFor(registry, Gender.FEMALE)
                .stream().map(d -> d.key().path()).toList();

        assertEquals(List.of("coat", "female/dress"), paths);
    }

    @Test
    void garmentNameIsTheLastSegment() {
        assertEquals("shirt", GenderFilter.garmentName(def(LayerCategory.CLOTHES, "male/shirt", 0)));
        assertEquals("coat", GenderFilter.garmentName(def(LayerCategory.CLOTHES, "coat", 0)));
    }

    @Test
    void nullArgumentsAreRejectedNotThrown() {
        assertFalse(GenderFilter.appliesTo(null, Gender.MALE));
        assertFalse(GenderFilter.appliesTo(def(LayerCategory.CLOTHES, "coat", 0), null));
        assertTrue(GenderFilter.clothesFor(null, Gender.MALE).isEmpty());
    }

    @Test
    void genderParsingIsCaseInsensitiveAndRejectsNonsense() {
        assertEquals(Gender.MALE, Gender.parse("male"));
        assertEquals(Gender.FEMALE, Gender.parse("FEMALE"));
        assertEquals(Gender.MALE, Gender.parse(null));
        assertThrows(IllegalArgumentException.class, () -> Gender.parse("robot"));
    }
}
