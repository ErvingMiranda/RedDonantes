package ni.edu.uam.reddonantes.service;

import jakarta.persistence.PersistenceException;
import ni.edu.uam.reddonantes.dao.ConfiguracionBDException;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Sexo;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.JDBCConnectionException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.net.SocketException;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Reglas puras del servicio: no necesitan base de datos.
class DonanteServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 29);
    // Departamento es de solo lectura y su constructor es protegido; para validar basta una subclase anónima.
    private static final Departamento MANAGUA = new Departamento() {
    };

    private static DatosDonante datosValidos() {
        return new DatosDonante("001-150390-0001A", "Ana Lucía", "Prueba Uno", LocalDate.of(1990, 3, 15), Sexo.F,
                GrupoAbo.O, FactorRh.NEGATIVO, MANAGUA, "8800-0001", "ana@example.org", null, null);
    }

    private static DatosDonante conCedula(String cedula) {
        DatosDonante d = datosValidos();
        return new DatosDonante(cedula, d.nombres(), d.apellidos(), d.fechaNacimiento(), d.sexo(), d.grupoAbo(),
                d.factorRh(), d.departamento(), d.telefono(), d.correo(), d.impedimentoHasta(), d.impedimentoMotivo());
    }

    private static DatosDonante conNombres(String nombres, String apellidos) {
        DatosDonante d = datosValidos();
        return new DatosDonante(d.cedula(), nombres, apellidos, d.fechaNacimiento(), d.sexo(), d.grupoAbo(),
                d.factorRh(), d.departamento(), d.telefono(), d.correo(), d.impedimentoHasta(), d.impedimentoMotivo());
    }

    private static DatosDonante conNacimiento(LocalDate nacimiento) {
        DatosDonante d = datosValidos();
        return new DatosDonante(d.cedula(), d.nombres(), d.apellidos(), nacimiento, d.sexo(), d.grupoAbo(),
                d.factorRh(), d.departamento(), d.telefono(), d.correo(), d.impedimentoHasta(), d.impedimentoMotivo());
    }

    private static DatosDonante conContacto(String telefono, String correo) {
        DatosDonante d = datosValidos();
        return new DatosDonante(d.cedula(), d.nombres(), d.apellidos(), d.fechaNacimiento(), d.sexo(), d.grupoAbo(),
                d.factorRh(), d.departamento(), telefono, correo, d.impedimentoHasta(), d.impedimentoMotivo());
    }

    private static DatosDonante conImpedimento(LocalDate hasta, String motivo) {
        DatosDonante d = datosValidos();
        return new DatosDonante(d.cedula(), d.nombres(), d.apellidos(), d.fechaNacimiento(), d.sexo(), d.grupoAbo(),
                d.factorRh(), d.departamento(), d.telefono(), d.correo(), hasta, motivo);
    }

    private static Map<CampoDonante, String> validar(DatosDonante datos) {
        return DonanteService.validar(datos, HOY);
    }

    @Nested
    class Ficha {

        @Test
        void datosCompletosNoTienenErrores() {
            assertTrue(validar(datosValidos()).isEmpty());
        }

        @Test
        void fichaVaciaMarcaLosSieteObligatoriosEnElOrdenDelFormulario() {
            DatosDonante vacia = new DatosDonante("", " ", null, null, null, null, null, null, "", "", null, "");

            Map<CampoDonante, String> errores = validar(vacia);

            assertEquals(List.of(CampoDonante.CEDULA, CampoDonante.NOMBRES, CampoDonante.APELLIDOS,
                    CampoDonante.FECHA_NACIMIENTO, CampoDonante.SEXO, CampoDonante.GRUPO, CampoDonante.DEPARTAMENTO),
                    List.copyOf(errores.keySet()));
            assertEquals("Escriba la cédula.", errores.get(CampoDonante.CEDULA));
        }

        @Test
        void cedulaConFormatoDistintoAlDelCheck() {
            for (String cedula : List.of("123", "001-150390-0001", "001150390-0001A", "001-15039-00012A",
                    "001-150390-0001AB", "A01-150390-0001A")) {
                assertEquals("Use el formato 000-000000-0000A.", validar(conCedula(cedula)).get(CampoDonante.CEDULA),
                        cedula);
            }
        }

        @Test
        void cedulaEnMinusculaYConEspaciosSeNormaliza() {
            DatosDonante datos = conCedula("  001-150390-0001a ");

            assertEquals("001-150390-0001A", datos.cedula());
            assertTrue(validar(datos).isEmpty());
        }

        @Test
        void nombresSinEspaciosSobrantesYConLargoMaximo() {
            assertEquals("Ana Lucía", conNombres("  Ana   Lucía ", "Prueba").nombres());
            assertEquals("Escriba los apellidos.", validar(conNombres("Ana", "   ")).get(CampoDonante.APELLIDOS));
            assertEquals("Use como máximo 80 caracteres.",
                    validar(conNombres("a".repeat(81), "Prueba")).get(CampoDonante.NOMBRES));
            assertTrue(validar(conNombres("a".repeat(80), "Prueba")).isEmpty());
        }

        @Test
        void nacimientoNoFuturoYPosteriorA1900() {
            assertEquals("La fecha no puede ser posterior a hoy.",
                    validar(conNacimiento(HOY.plusDays(1))).get(CampoDonante.FECHA_NACIMIENTO));
            assertEquals("La fecha debe ser posterior al 01/01/1900.",
                    validar(conNacimiento(LocalDate.of(1900, 1, 1))).get(CampoDonante.FECHA_NACIMIENTO));
            assertTrue(validar(conNacimiento(LocalDate.of(1900, 1, 2))).isEmpty());
            assertTrue(validar(conNacimiento(HOY)).isEmpty(), "La edad de 18 a 65 años es regla de aptitud (E)");
        }

        @Test
        void grupoSinFactorRhEsIncompleto() {
            DatosDonante d = datosValidos();
            DatosDonante sinRh = new DatosDonante(d.cedula(), d.nombres(), d.apellidos(), d.fechaNacimiento(), d.sexo(),
                    GrupoAbo.AB, null, d.departamento(), d.telefono(), d.correo(), null, null);

            assertEquals("Elija el grupo ABO/Rh.", validar(sinRh).get(CampoDonante.GRUPO));
        }

        @Test
        void correoOpcionalPeroConFormato() {
            assertNull(conContacto(null, "   ").correo());
            assertTrue(validar(conContacto(null, "")).isEmpty());
            for (String correo : List.of("sin-arroba", "a@b", "a b@c.org", "@ejemplo.org")) {
                assertEquals("Escriba un correo válido o déjelo vacío.",
                        validar(conContacto(null, correo)).get(CampoDonante.CORREO), correo);
            }
            assertEquals("Use como máximo 120 caracteres.",
                    validar(conContacto(null, "a".repeat(110) + "@example.org")).get(CampoDonante.CORREO));
        }

        @Test
        void telefonoOpcionalConDigitosYSignosHabituales() {
            assertTrue(validar(conContacto("+505 (2) 2222-3333", null)).isEmpty());
            assertEquals("Use solo números, espacios, guiones, + o paréntesis.",
                    validar(conContacto("88OO-0001", null)).get(CampoDonante.TELEFONO));
            assertEquals("Use como máximo 20 caracteres.",
                    validar(conContacto("8".repeat(21), null)).get(CampoDonante.TELEFONO));
        }

        @Test
        void motivoDeImpedimentoExigeFechaDeFin() {
            assertEquals("Indique hasta cuándo rige el impedimento.",
                    validar(conImpedimento(null, "Viaje")).get(CampoDonante.IMPEDIMENTO_HASTA));
            assertTrue(validar(conImpedimento(HOY.plusDays(20), null)).isEmpty());
            assertEquals("Use como máximo 200 caracteres.",
                    validar(conImpedimento(HOY, "x".repeat(201))).get(CampoDonante.IMPEDIMENTO_MOTIVO));
        }

        @Test
        void datosDeUnDonanteSeAplicanYSeLeenIgual() {
            Donante donante = new Donante();
            datosValidos().aplicarA(donante);

            assertEquals(datosValidos(), DatosDonante.de(donante));
        }
    }

    @Nested
    class Baja {

        @Test
        void bajaValida() {
            assertTrue(DonanteService.validarBaja(HOY, "A petición del donante", HOY).isEmpty());
        }

        @Test
        void bajaSinFechaNiMotivo() {
            Map<CampoDonante, String> errores = DonanteService.validarBaja(null, null, HOY);

            assertEquals("Indique la fecha de la baja.", errores.get(CampoDonante.FECHA_BAJA));
            assertEquals("Escriba el motivo de la baja.", errores.get(CampoDonante.MOTIVO_BAJA));
        }

        @Test
        void bajaConFechaFuturaOMotivoDemasiadoLargo() {
            assertEquals("La fecha de la baja no puede ser posterior a hoy.",
                    DonanteService.validarBaja(HOY.plusDays(1), "Motivo", HOY).get(CampoDonante.FECHA_BAJA));
            assertEquals("Use como máximo 200 caracteres.",
                    DonanteService.validarBaja(HOY, "x".repeat(201), HOY).get(CampoDonante.MOTIVO_BAJA));
        }

        @Test
        void laBajaConservaElInvarianteDelEsquemaYReactivarLoDeshace() {
            Donante donante = new Donante();
            donante.darDeBaja(HOY, "Motivo");
            assertFalse(donante.isActivo());
            assertEquals(HOY, donante.getFechaBaja());

            donante.reactivar();
            assertTrue(donante.isActivo());
            assertNull(donante.getFechaBaja());
            assertNull(donante.getMotivoBaja());
        }
    }

    @Nested
    class TraduccionDeErrores {

        // Como llega de Hibernate: PersistenceException → ConstraintViolationException → SQLException del driver.
        private RuntimeException violacion(String sqlState, String restriccion) {
            SQLException driver = new SQLException("simulado", sqlState);
            return new PersistenceException("simulado",
                    new ConstraintViolationException("simulado", driver, restriccion));
        }

        private RuntimeException errorSql(String sqlState) {
            return new PersistenceException("simulado", new SQLException("simulado", sqlState));
        }

        @Test
        void cedulaDuplicadaVaJuntoAlCampo() {
            RuntimeException traducido = DonanteService.traducir(violacion("23505", "uq_donante_cedula"));

            DonanteInvalidoException invalido = assertInstanceOf(DonanteInvalidoException.class, traducido);
            assertEquals(Map.of(CampoDonante.CEDULA, "Ya existe un donante con esta cédula."), invalido.getErrores());
        }

        @Test
        void reglaDelEsquemaConocidaVaJuntoASuCampo() {
            DonanteInvalidoException invalido = assertInstanceOf(DonanteInvalidoException.class,
                    DonanteService.traducir(violacion("23514", "ck_donante_correo")));

            assertEquals(Map.of(CampoDonante.CORREO, "Escriba un correo válido o déjelo vacío."), invalido.getErrores());
        }

        @Test
        void reglaDelEsquemaDesconocidaDaUnMensajeGeneral() {
            ServicioException servicio = assertInstanceOf(ServicioException.class,
                    DonanteService.traducir(violacion("23514", null)));

            assertFalse(servicio.isSinConexion());
            assertEquals("La base de datos rechazó los datos porque no cumplen una regla del registro.",
                    servicio.getMessage());
        }

        @Test
        void departamentoInexistenteVaJuntoAlCampo() {
            DonanteInvalidoException invalido = assertInstanceOf(DonanteInvalidoException.class,
                    DonanteService.traducir(violacion("23503", "fk_donante_departamento")));

            assertTrue(invalido.getErrores().containsKey(CampoDonante.DEPARTAMENTO));
        }

        @Test
        void bloqueoAgotadoPideReintentarSinMarcarDesconexion() {
            ServicioException servicio = assertInstanceOf(ServicioException.class,
                    DonanteService.traducir(errorSql("55P03")));

            assertFalse(servicio.isSinConexion());
            assertTrue(servicio.getMessage().startsWith("Otro operador está modificando este donante."));
        }

        @Test
        void fallosDeConexionOfrecenReintentar() {
            // La última: HikariCP agotó la espera porque la base no respondía; trae el SQLSTATE de ese fallo.
            for (RuntimeException error : List.of(errorSql("08006"), errorSql("08001"), errorSql("57P01"),
                    errorSql("53300"), new PersistenceException("red", new SocketException("Connection reset")),
                    new JDBCConnectionException("Unable to acquire JDBC Connection",
                            new SQLTransientConnectionException("simulado", "08001")))) {
                ServicioException servicio = assertInstanceOf(ServicioException.class, DonanteService.traducir(error));
                assertTrue(servicio.isSinConexion(), error.getCause().toString());
            }
        }

        // Como llega cuando las conexiones del pool siguen ocupadas al acabar la espera de HikariCP: sin SQLSTATE.
        @Test
        void poolOcupadoPideEsperarSinMarcarDesconexion() {
            RuntimeException espera = new JDBCConnectionException("Unable to acquire JDBC Connection",
                    new SQLTransientConnectionException("simulado"));
            ServicioException servicio = assertInstanceOf(ServicioException.class, DonanteService.traducir(espera));

            assertFalse(servicio.isSinConexion());
            assertEquals("La base de datos está ocupada. Espere unos segundos e intente de nuevo.", servicio.getMessage());
        }

        @Test
        void credencialesRechazadasYFaltaDeConfiguracion() {
            ServicioException credenciales = assertInstanceOf(ServicioException.class,
                    DonanteService.traducir(errorSql("28P01")));
            ServicioException configuracion = assertInstanceOf(ServicioException.class,
                    DonanteService.traducir(new ConfiguracionBDException("Falta la variable de entorno BD_URL.")));

            assertTrue(credenciales.isSinConexion());
            assertTrue(configuracion.isSinConexion());
            assertTrue(configuracion.getMessage().endsWith("Falta la variable de entorno BD_URL."));
        }

        @Test
        void losRechazosDelServicioPasanSinCambios() {
            ConflictoException conflicto = new ConflictoException("El donante ya está activo.");

            assertSame(conflicto, DonanteService.traducir(conflicto));
        }

        @Test
        void errorSinCausaConocidaDaUnMensajeGeneral() {
            ServicioException servicio = assertInstanceOf(ServicioException.class,
                    DonanteService.traducir(new IllegalArgumentException("inesperado")));

            assertFalse(servicio.isSinConexion());
            assertTrue(servicio.getMessage().startsWith("No se pudo completar la operación."));
        }
    }
}
