package com.fevida.expedientes;

import javafx.geometry.Rectangle2D;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VentanaTest {
    @Test
    void cabeDentroDelAreaUtilIncluyendoPantallasPequenasYEscaladas() {
        for (var pantalla : new Rectangle2D[]{
                new Rectangle2D(0,0,1366,728),
                new Rectangle2D(0,0,960,540),
                new Rectangle2D(0,0,640,440),
                new Rectangle2D(-1920,40,1920,1040)}) {
            var ventana=App.limitesIniciales(pantalla);
            assertTrue(ventana.getMinX()>pantalla.getMinX());
            assertTrue(ventana.getMinY()>pantalla.getMinY());
            assertTrue(ventana.getMaxX()<pantalla.getMaxX());
            assertTrue(ventana.getMaxY()<pantalla.getMaxY());
            assertEquals(pantalla.getMinX()+pantalla.getWidth()/2,ventana.getMinX()+ventana.getWidth()/2,0.01);
            assertEquals(pantalla.getMinY()+pantalla.getHeight()/2,ventana.getMinY()+ventana.getHeight()/2,0.01);
        }
    }
    @Test
    void enPantallasGrandesAbreConUnTamanoModerado() {
        var ventana=App.limitesIniciales(new Rectangle2D(0,0,1920,1040));
        assertEquals(1100,ventana.getWidth());
        assertEquals(760,ventana.getHeight());
        assertEquals(410,ventana.getMinX());
        assertEquals(140,ventana.getMinY());
    }
}

