package pe.vanguard.scn.proyecciones;

import org.junit.jupiter.api.Test;
import pe.vanguard.scn.proyecciones.dominio.Simulador;
import pe.vanguard.scn.proyecciones.dominio.Simulador.Ajuste;
import pe.vanguard.scn.proyecciones.dominio.Simulador.Filtro;
import pe.vanguard.scn.proyecciones.dominio.Simulador.Lote;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SimuladorTest {
    private static final Filtro TODO = new Filtro(null, null, null, null);

    @Test
    void desplazarUnaSemanaMueveTodoElVolumen() {
        assertArrayEquals(new double[]{0, 10, 20, 0}, Simulador.desplazar(new double[]{10, 20, 0, 0}, 7), 1e-9);
    }

    @Test
    void desplazarPorDiasRepartePorFraccionYConservaTotal() {
        double[] r = Simulador.desplazar(new double[]{0, 70, 0, 0}, 3);
        assertArrayEquals(new double[]{0, 40, 30, 0}, r, 1e-9);
        assertEquals(70, Simulador.total(r), 1e-9);
        double[] atras = Simulador.desplazar(new double[]{0, 70, 0, 0}, -3);
        assertArrayEquals(new double[]{30, 40, 0, 0}, atras, 1e-9);
    }

    @Test
    void desplazarNoPierdeVolumenEnLosBordes() {
        assertEquals(30, Simulador.total(Simulador.desplazar(new double[]{0, 0, 10, 20}, 14)), 1e-9);
    }

    @Test
    void puntoReparteProporcionalYSoloAlFiltro() {
        Lote a = new Lote("F1", "GENERAL", "V1", 1, new double[]{0, 30, 0});
        Lote b = new Lote("F1", "GENERAL", "V1", 1, new double[]{0, 10, 0});
        Lote c = new Lote("F2", "GENERAL", "V1", 1, new double[]{0, 50, 0});
        Simulador.aplicar(List.of(a, b, c), List.of(new Ajuste("PUNTO", new Filtro("F1", null, null, null), 1, 60)));
        assertEquals(45, a.valores()[1], 1e-9);
        assertEquals(15, b.valores()[1], 1e-9);
        assertEquals(50, c.valores()[1], 1e-9);
    }

    @Test
    void puntoSobreGrupoEnCeroReparteEnPartesIguales() {
        Lote a = new Lote("F1", "S", "V", 1, new double[]{0, 0});
        Lote b = new Lote("F1", "S", "V", 1, new double[]{0, 0});
        Simulador.aplicar(List.of(a, b), List.of(new Ajuste("PUNTO", TODO, 0, 100)));
        assertEquals(50, a.valores()[0], 1e-9);
        assertEquals(50, b.valores()[0], 1e-9);
    }

    @Test
    void escalaYDesplazamientoSeFijanYRestablecerVuelveAlOriginal() {
        Lote a = new Lote("F1", "S", "V", 1, new double[]{0, 100, 0});
        Simulador.aplicar(List.of(a), List.of(
                new Ajuste("ESCALA", TODO, 0, 1.2),
                new Ajuste("ESCALA", TODO, 0, 1.1),
                new Ajuste("DESPLAZAMIENTO", TODO, 0, 7)));
        assertArrayEquals(new double[]{0, 0, 110}, a.valores(), 1e-9);
        Simulador.aplicar(List.of(a), List.of(new Ajuste("RESTABLECER", TODO, 0, 0)));
        assertArrayEquals(new double[]{0, 100, 0}, a.valores(), 1e-9);
    }
}
