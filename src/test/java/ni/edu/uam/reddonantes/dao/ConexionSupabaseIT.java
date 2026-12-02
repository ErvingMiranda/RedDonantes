package ni.edu.uam.reddonantes.dao;

import jakarta.persistence.EntityManager;
import ni.edu.uam.reddonantes.model.Departamento;
import ni.edu.uam.reddonantes.model.Donante;
import ni.edu.uam.reddonantes.model.FactorRh;
import ni.edu.uam.reddonantes.model.GrupoAbo;
import ni.edu.uam.reddonantes.model.Sexo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Prueba de integración contra Supabase. Las credenciales vienen solo del entorno; sin BD_URL se omite.
@EnabledIfEnvironmentVariable(named = "BD_URL", matches = ".+")
class ConexionSupabaseIT {

    @AfterAll
    static void cerrarFabrica() {
        JPAUtil.cerrar();
    }

    @Test
    void conectaConLaCuentaDeAplicacion() {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            Object[] fila = (Object[]) em.createNativeQuery("SELECT current_user, version()")
                    .getSingleResult();
            String usuario = fila[0].toString();
            String version = fila[1].toString();
            System.out.println("Conectado como " + usuario + " a " + version);

            // La aplicación nunca debe entrar con postgres ni con otro rol administrativo.
            assertTrue(usuario.startsWith("rd_"), "Se esperaba una cuenta rd_*, se obtuvo " + usuario);
            assertTrue(version.startsWith("PostgreSQL"), "Versión inesperada: " + version);
        } finally {
            em.close();
        }
    }

    @Test
    void leeElCatalogoDeDepartamentos() {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            List<Departamento> departamentos = em
                    .createQuery("SELECT d FROM Departamento d ORDER BY d.nombre", Departamento.class)
                    .getResultList();

            // V003 carga los 15 departamentos y las 2 regiones autónomas.
            assertEquals(17, departamentos.size());
            assertTrue(departamentos.stream().anyMatch(d -> d.getNombre().equals("Río San Juan")));
        } finally {
            em.close();
        }
    }

    // Al crear la fábrica, hbm2ddl=validate ya comparó Donante con la tabla; aquí se lee una fila de S001.
    @Test
    void leeUnDonanteDeLaSemilla() {
        EntityManager em = JPAUtil.crearEntityManager();
        try {
            Donante donante = em.createQuery("""
                            SELECT d FROM Donante d JOIN FETCH d.departamento
                            WHERE d.cedula = :cedula""", Donante.class)
                    .setParameter("cedula", "161-090970-0010K")
                    .getSingleResult();

            assertEquals(Sexo.M, donante.getSexo());
            assertEquals(GrupoAbo.A, donante.getGrupoAbo());
            assertEquals(FactorRh.POSITIVO, donante.getFactorRh());
            assertEquals("Estelí", donante.getDepartamento().getNombre());
            assertFalse(donante.isActivo());
            assertNotNull(donante.getFechaBaja());
            assertNotNull(donante.getCreadoEn());
        } finally {
            em.close();
        }
    }
}
