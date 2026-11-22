package com.fube.inventario.servicios;

import com.fube.inventario.dto.ProductoStockDTO;
import com.fube.inventario.modelos.Producto;
import com.fube.inventario.repositorio.ProductoRepositorio;
import com.fube.inventario.repositorio.ReservaRepositorio;
import com.fube.inventario.excepciones.*;
import com.fube.inventario.dto.ReservaRequestDTO;
import com.fube.inventario.dto.ReservaResponseDTO;
import com.fube.inventario.modelos.Reserva;
import com.fube.inventario.modelos.EstadoReserva;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventarioServicioTest {

    @Mock
    private ProductoRepositorio productoRepositorio;

    @Mock
    private ReservaRepositorio reservaRepositorio;

    @InjectMocks
    private InventarioServicio inventarioServicio;

    private Producto productoEjemplo;

    @BeforeEach
    void setUp() {
        productoEjemplo = Producto.builder()
                .id(1L)
                .nombre("Teclado Mecánico RGB")
                .cantidadDisponible(50)
                .build();
    }

    @Test
    void consultarStock_CuandoProductoExiste_DebeRetornarDTO() {
        // GIVEN: Le enseñamos al mock que al buscar por ID 1L devuelva el productoEjemplo
        when(productoRepositorio.findById(1L)).thenReturn(Optional.of(productoEjemplo));

        // WHEN: Ejecutamos la llamada al servicio
        ProductoStockDTO resultado = inventarioServicio.consultarStock(1L);

        // THEN: Verificamos los resultados devueltos y la interacción con el repositorio
        assertNotNull(resultado);
        assertEquals(1L, resultado.getId());
        assertEquals("Teclado Mecánico RGB", resultado.getNombre());
        assertEquals(50, resultado.getCantidadDisponible());
        verify(productoRepositorio, times(1)).findById(1L);
    }
    @Test
    void consultarStock_CuandoProductoNoExiste_DebeLanzarExcepcion() {
        // GIVEN: Le enseñamos al mock que al buscar la ID 99L devuelva un Optional vacío
        when(productoRepositorio.findById(99L)).thenReturn(Optional.empty());

        // WHEN & THEN: Verificamos que al llamar a consultarStock se lance la excepción esperada
        assertThrows(RecursoNoEncontradoException.class, () -> {
            inventarioServicio.consultarStock(99L);
        });

        // Verificamos que se haya consultado al repositorio exactamente 1 vez
        verify(productoRepositorio, times(1)).findById(99L);
    }

    @Test
    void reservarStock_CuandoHayStockSuficiente_DebeDescontarStockYCrearReserva() {
        // GIVEN: Preparamos la solicitud de 10 unidades
        ReservaRequestDTO request = new ReservaRequestDTO();
        request.setProductoId(1L);
        request.setPedidoId(100L);
        request.setCantidad(10);

        Reserva reservaGuardada = Reserva.builder()
                .id(10L)
                .producto(productoEjemplo)
                .pedidoId(100L)
                .cantidad(10)
                .estado(EstadoReserva.ACTIVA)
                .build();

        when(productoRepositorio.findById(1L)).thenReturn(Optional.of(productoEjemplo));
        when(reservaRepositorio.save(any(Reserva.class))).thenReturn(reservaGuardada);

        // WHEN: Invocamos la reserva
        ReservaResponseDTO respuesta = inventarioServicio.reservarStock(request);

        // THEN: Validamos la respuesta y la reducción de stock
        assertNotNull(respuesta);
        assertEquals(10L, respuesta.getId());
        assertEquals(EstadoReserva.ACTIVA, respuesta.getEstado());
        assertEquals(40, productoEjemplo.getCantidadDisponible()); // 50 iniciales - 10 reservadas

        // Verificamos que se hayan guardado el producto actualizado y la reserva
        verify(productoRepositorio).save(productoEjemplo);
        verify(reservaRepositorio).save(any(Reserva.class));
    }
     @Test
    void reservarStock_CuandoStockEsInsuficiente_DebeLanzarExcepcionYNoGuardar() {
        // GIVEN: El producto tiene 50 unidades, pero solicitamos 60
        ReservaRequestDTO request = new ReservaRequestDTO();
        request.setProductoId(1L);
        request.setPedidoId(100L);
        request.setCantidad(60);

        when(productoRepositorio.findById(1L)).thenReturn(Optional.of(productoEjemplo));

        // WHEN & THEN: Comprobamos que se lance la excepción SinStockSuficienteException
        assertThrows(SinStockSuficienteException.class, () -> {
            inventarioServicio.reservarStock(request);
        });

        // Verificamos que jamás se haya llamado a save() en la tabla de reservas
        verify(reservaRepositorio, never()).save(any(Reserva.class));
    }
    @Test
    void liberarReservaPorPedido_CuandoReservaEstaActiva_DebeDevolverStockYCambiarEstado() {
        // GIVEN: Producto con 40 unidades y reserva activa de 10 unidades para el pedido 100L
        productoEjemplo.setCantidadDisponible(40);

        Reserva reservaActiva = Reserva.builder()
                .id(10L)
                .producto(productoEjemplo)
                .pedidoId(100L)
                .cantidad(10)
                .estado(EstadoReserva.ACTIVA)
                .build();

        when(reservaRepositorio.findByPedidoId(100L)).thenReturn(List.of(reservaActiva));

        // WHEN: Ejecutamos la liberación
        inventarioServicio.liberarReservaPorPedido(100L);

        // THEN: Verificamos cambio de estado a LIBERADA y reintegro del stock (40 + 10 = 50)
        assertEquals(EstadoReserva.LIBERADA, reservaActiva.getEstado());
        assertEquals(50, productoEjemplo.getCantidadDisponible());

        // Verificamos la persistencia de ambos cambios
        verify(reservaRepositorio).save(reservaActiva);
        verify(productoRepositorio).save(productoEjemplo);
    }
}