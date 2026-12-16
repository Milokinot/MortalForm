package morltal.mas;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MusicCodeTest {

    @Test
    void formatsInTheDocumentedShape() {
        assertEquals("MAS-CAV-0012", MusicCode.of(MusicContext.CAV, 12).format());
        assertEquals("MAS-AMB-0001", MusicCode.of(MusicContext.AMB, 1).format());
        assertEquals("MAS-SLE-9999", MusicCode.of(MusicContext.SLE, 9999).format());
    }

    @Test
    void parsesWhatItFormats() {
        for (MusicContext context : MusicContext.values()) {
            MusicCode code = new MusicCode(context, 7);
            assertEquals(code, MusicCode.parse(code.format()));
        }
    }

    @Test
    void rejectsMalformedCodes() {
        List<String> bad = List.of(
                "", "MAS-CA-0012", "mas-cav-0012", "MAS-CAV-12", "MAS-CAV-00012",
                "MAS-XXX-0001", "MAS-CAV-0000", "XX-CAV-0012", "MAS-CAV-0012 ", " MAS-CAV-0012"
        );
        for (String raw : bad) {
            assertFalse(MusicCode.isValid(raw), "should reject: '" + raw + "'");
            assertThrows(IllegalArgumentException.class, () -> MusicCode.parse(raw), raw);
        }
    }

    @Test
    void sequenceZeroIsReservedForUnassigned() {
        assertThrows(IllegalArgumentException.class, () -> MusicCode.parse("MAS-CAV-0000"));
        assertThrows(IllegalArgumentException.class, () -> new MusicCode(MusicContext.CAV, 0));
        assertThrows(IllegalArgumentException.class, () -> new MusicCode(MusicContext.CAV, 10000));
    }

    @Test
    void sortingIsPlainStringOrderAndLocaleFree() {
        List<MusicCode> codes = new java.util.ArrayList<>(List.of(
                MusicCode.parse("MAS-CMB-0001"),
                MusicCode.parse("MAS-AMB-0002"),
                MusicCode.parse("MAS-AMB-0001")
        ));
        codes.sort(null);
        assertEquals(List.of("MAS-AMB-0001", "MAS-AMB-0002", "MAS-CMB-0001"),
                codes.stream().map(MusicCode::format).toList());
    }

    @Test
    void toStringIsTheCode() {
        assertEquals("MAS-VIL-0007", MusicCode.parse("MAS-VIL-0007").toString());
    }
}
