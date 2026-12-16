package morltal.being.tree;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreeNameTest {

    @Test
    void parsesGenderFolder() {
        TreeName name = TreeName.parse("{0} Macho");
        assertEquals(TreeName.Kind.GENDER, name.kind());
        assertEquals(0, name.number());
        assertEquals("Macho", name.label());
        assertEquals("macho", name.slug());
    }

    @Test
    void parsesCategoryWithAccentAndSpace() {
        TreeName name = TreeName.parse("[128] Roupas superiores");
        assertEquals(TreeName.Kind.CATEGORY, name.kind());
        assertEquals(128, name.number());
        assertEquals("roupas-superiores", name.slug());
    }

    @Test
    void stripsAccentsFromPortugueseLabels() {
        assertEquals("chapeus", TreeName.parse("[1024] Chapéus").slug());
        assertEquals("calca", TreeName.parse("(8) Calça").slug());
        assertEquals("acessorio-de-cabelo", TreeName.parse("(1024) Acessório de cabelo").slug());
        assertEquals("mancha-de-nascenca", TreeName.parse("(8192) mancha de nascença").slug());
    }

    @Test
    void parsesSubLayer() {
        TreeName name = TreeName.parse("(2097152) Barba");
        assertEquals(TreeName.Kind.SUBLAYER, name.kind());
        assertEquals(2097152, name.number());
        assertEquals("barba", name.slug());
    }

    @Test
    void parsesAnimationFrame() {
        TreeName name = TreeName.parse("$16$");
        assertEquals(TreeName.Kind.FRAME, name.kind());
        assertEquals(16, name.number());
        assertEquals("16", name.slug());
    }

    @Test
    void labelIsOptional() {
        TreeName name = TreeName.parse("[8]");
        assertEquals(TreeName.Kind.CATEGORY, name.kind());
        assertEquals(8, name.number());
        assertEquals("8", name.label());
        assertEquals("8", name.slug());
    }

    @Test
    void plainFolderIsNotALayer() {
        TreeName name = TreeName.parse("misc");
        assertEquals(TreeName.Kind.PLAIN, name.kind());
        assertFalse(name.isLayerSegment());
    }

    @Test
    void malformedNumberIsPlainInsteadOfCrashing() {
        assertEquals(TreeName.Kind.PLAIN, TreeName.parse("[x] Hats").kind());
        assertEquals(TreeName.Kind.PLAIN, TreeName.parse("[12 Hats").kind());
    }

    @Test
    void powerOfTwoRule() {
        assertTrue(TreeName.isPowerOfTwo(0));
        assertTrue(TreeName.isPowerOfTwo(2));
        assertTrue(TreeName.isPowerOfTwo(1024));
        assertTrue(TreeName.isPowerOfTwo(4194304));
        assertFalse(TreeName.isPowerOfTwo(3));
        assertFalse(TreeName.isPowerOfTwo(96));
        assertFalse(TreeName.isPowerOfTwo(-4));
    }

    @Test
    void slugifyNeverReturnsEmpty() {
        assertEquals("layer", TreeName.slugify(""));
        assertEquals("layer", TreeName.slugify("!!!"));
        assertEquals("a-b", TreeName.slugify("  A   b  "));
    }
}
