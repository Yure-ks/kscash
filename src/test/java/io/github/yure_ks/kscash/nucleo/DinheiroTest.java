package io.github.yure_ks.kscash.nucleo;

import io.github.yure_ks.kscash.api.Dinheiro;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class DinheiroTest {
    @Test
    public void formata() {
        assertEquals("K$ 0,00", Dinheiro.formatar(0));
        assertEquals("K$ 0,05", Dinheiro.formatar(5));
        assertEquals("K$ 1,00", Dinheiro.formatar(Dinheiro.deKs(1)));
        assertEquals("K$ 1.234,56", Dinheiro.formatar(123_456));
        assertEquals("-K$ 1.000.000,00", Dinheiro.formatar(-100_000_000));
    }

    @Test
    public void leValoresDigitados() {
        assertEquals(5_000, Dinheiro.ler("50").orElseThrow());
        assertEquals(250, Dinheiro.ler("K$ 2,5").orElseThrow());
        assertEquals(123_456, Dinheiro.ler(" 1.234,56 ").orElseThrow());
        assertEquals(123_456, Dinheiro.ler("1234,56").orElseThrow());
    }

    @Test
    public void recusaTextoDuvidoso() {
        String[] ruins = {null, "", "-5", "1.5", "1,234", "12.34,00", "1e3", "abc",
                "99999999999999", "1,2,3"};
        for (String texto : ruins) {
            assertFalse("aceitou " + texto, Dinheiro.ler(texto).isPresent());
        }
    }
}
