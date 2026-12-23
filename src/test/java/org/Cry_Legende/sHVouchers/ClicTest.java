package org.Cry_Legende.sHVouchers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClicTest {

    private static Clic.Instant a(long ms, int tick) {
        return new Clic.Instant(ms * 1_000_000L, tick);
    }

    @Test
    void premierClic() {
        assertEquals(Clic.NOUVEAU, Clic.suite(null, a(0, 100)));
    }

    @Test
    void deuxPaquetsDuMemeClic() {
        assertEquals(Clic.DOUBLE, Clic.suite(a(0, 100), a(1, 100)));
    }

    @Test
    void boutonGardeEnfonceUneSeuleFoisNouveau() {
        Clic.Instant avant = null;
        int nouveaux = 0;
        for (int i = 0; i < 20; i++) {
            Clic.Instant clic = a(i * 200L, 100 + i * 4);
            if (Clic.suite(avant, clic) == Clic.NOUVEAU) nouveaux++;
            avant = clic;
        }
        assertEquals(1, nouveaux);
    }

    @Test
    void relacheEntreDeuxClics() {
        assertEquals(Clic.MAINTENU, Clic.suite(a(0, 100), a(349, 107)));
        assertEquals(Clic.NOUVEAU, Clic.suite(a(0, 100), a(350, 107)));
        assertEquals(Clic.NOUVEAU, Clic.suite(a(0, 100), a(5_000, 200)));
    }

    /** Le serveur gèle deux secondes pendant l'appui : les clics en attente arrivent au tick suivant. */
    @Test
    void gelDuServeur() {
        assertEquals(Clic.MAINTENU, Clic.suite(a(0, 100), a(2_000, 101)));
        // Il rattrape son retard : les ticks s'enchaînent plus vite que le temps
        assertEquals(Clic.MAINTENU, Clic.suite(a(2_000, 101), a(2_200, 121)));
    }
}
