package com.energia.consumernode;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Testes dos perfis de utilizacao (janelas horarias) e de producao. */
class ProfileRulesTest {

    private static Device consumerWindow(Integer start, Integer end) {
        Device d = new Device();
        d.setType(DeviceType.CONSUMPTION);
        d.setUsageStartHour(start);
        d.setUsageEndHour(end);
        return d;
    }

    @Test
    void semJanelaOPerfilEContinuo() {
        assertTrue(ProfileRules.inWindow(consumerWindow(null, null), 3));
        assertTrue(ProfileRules.inWindow(consumerWindow(8, 8), 15));
    }

    @Test
    void janelaNormal() {
        Device d = consumerWindow(8, 18);
        assertTrue(ProfileRules.inWindow(d, 8));
        assertTrue(ProfileRules.inWindow(d, 17.9));
        assertFalse(ProfileRules.inWindow(d, 18));
        assertFalse(ProfileRules.inWindow(d, 7.9));
    }

    @Test
    void janelaQuePassaAMeiaNoite() {
        Device d = consumerWindow(22, 6);
        assertTrue(ProfileRules.inWindow(d, 23));
        assertTrue(ProfileRules.inWindow(d, 3));
        assertFalse(ProfileRules.inWindow(d, 6));
        assertFalse(ProfileRules.inWindow(d, 12));
    }

    @Test
    void producaoSolarSegueOSol() {
        assertEquals(0.0, ProfileRules.productionFactor(ProductionType.SOLAR, 3), 0.001);
        assertEquals(1.0, ProfileRules.productionFactor(ProductionType.SOLAR, 12), 0.001);
        assertEquals(0.0, ProfileRules.productionFactor(ProductionType.SOLAR, 22), 0.001);
        assertTrue(ProfileRules.productionFactor(ProductionType.SOLAR, 9) < 1.0);
    }

    @Test
    void geradorEConstante() {
        assertEquals(1.0, ProfileRules.productionFactor(ProductionType.GENERATOR, 0), 0.001);
        assertEquals(1.0, ProfileRules.productionFactor(ProductionType.GENERATOR, 12), 0.001);
    }
}
