package ni.edu.uam.reddonantes.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity
@Table(name = "donante")
public class Donante {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cedula", nullable = false, length = 16)
    private String cedula;

    @Column(name = "nombres", nullable = false, length = 80)
    private String nombres;

    @Column(name = "apellidos", nullable = false, length = 80)
    private String apellidos;

    @Column(name = "fecha_nacimiento", nullable = false)
    private LocalDate fechaNacimiento;

    // La columna es varchar(1); con longitud 1 y sin esta anotación, Hibernate esperaría char(1) y la validación fallaría.
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "sexo", nullable = false, length = 1)
    private Sexo sexo;

    @Enumerated(EnumType.STRING)
    @Column(name = "grupo_abo", nullable = false, length = 2)
    private GrupoAbo grupoAbo;

    @Enumerated(EnumType.STRING)
    @Column(name = "factor_rh", nullable = false, length = 8)
    private FactorRh factorRh;

    @Column(name = "telefono", length = 20)
    private String telefono;

    @Column(name = "correo", length = 120)
    private String correo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "departamento_id", nullable = false)
    private Departamento departamento;

    @Column(name = "impedimento_hasta")
    private LocalDate impedimentoHasta;

    @Column(name = "impedimento_motivo", length = 200)
    private String impedimentoMotivo;

    @Column(name = "activo", nullable = false)
    private boolean activo = true;

    @Column(name = "fecha_baja")
    private LocalDate fechaBaja;

    @Column(name = "motivo_baja", length = 200)
    private String motivoBaja;

    // Lo pone la base (DEFAULT now()); la aplicación nunca lo escribe.
    @Column(name = "creado_en", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime creadoEn;

    public Donante() {
    }

    // Baja lógica: el donante queda inactivo con fecha y motivo, y su historial se conserva (ck_donante_baja).
    public void darDeBaja(LocalDate fecha, String motivo) {
        activo = false;
        fechaBaja = fecha;
        motivoBaja = motivo;
    }

    public void reactivar() {
        activo = true;
        fechaBaja = null;
        motivoBaja = null;
    }

    public String getNombreCompleto() {
        return nombres + " " + apellidos;
    }

    public Long getId() {
        return id;
    }

    public String getCedula() {
        return cedula;
    }

    public void setCedula(String cedula) {
        this.cedula = cedula;
    }

    public String getNombres() {
        return nombres;
    }

    public void setNombres(String nombres) {
        this.nombres = nombres;
    }

    public String getApellidos() {
        return apellidos;
    }

    public void setApellidos(String apellidos) {
        this.apellidos = apellidos;
    }

    public LocalDate getFechaNacimiento() {
        return fechaNacimiento;
    }

    public void setFechaNacimiento(LocalDate fechaNacimiento) {
        this.fechaNacimiento = fechaNacimiento;
    }

    public Sexo getSexo() {
        return sexo;
    }

    public void setSexo(Sexo sexo) {
        this.sexo = sexo;
    }

    public GrupoAbo getGrupoAbo() {
        return grupoAbo;
    }

    public void setGrupoAbo(GrupoAbo grupoAbo) {
        this.grupoAbo = grupoAbo;
    }

    public FactorRh getFactorRh() {
        return factorRh;
    }

    public void setFactorRh(FactorRh factorRh) {
        this.factorRh = factorRh;
    }

    public String getTelefono() {
        return telefono;
    }

    public void setTelefono(String telefono) {
        this.telefono = telefono;
    }

    public String getCorreo() {
        return correo;
    }

    public void setCorreo(String correo) {
        this.correo = correo;
    }

    public Departamento getDepartamento() {
        return departamento;
    }

    public void setDepartamento(Departamento departamento) {
        this.departamento = departamento;
    }

    public LocalDate getImpedimentoHasta() {
        return impedimentoHasta;
    }

    public void setImpedimentoHasta(LocalDate impedimentoHasta) {
        this.impedimentoHasta = impedimentoHasta;
    }

    public String getImpedimentoMotivo() {
        return impedimentoMotivo;
    }

    public void setImpedimentoMotivo(String impedimentoMotivo) {
        this.impedimentoMotivo = impedimentoMotivo;
    }

    public boolean isActivo() {
        return activo;
    }

    public LocalDate getFechaBaja() {
        return fechaBaja;
    }

    public String getMotivoBaja() {
        return motivoBaja;
    }

    public OffsetDateTime getCreadoEn() {
        return creadoEn;
    }
}
