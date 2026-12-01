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

import java.time.LocalDate;
import java.time.OffsetDateTime;

// Sin columnas de saldo ni estado: los deriva v_solicitud_saldo (SaldoSolicitud) de las unidades asignadas.
// Una solicitud no se edita ni se cancela después de registrarla (decisión de la entrega A).
@Entity
@Table(name = "solicitud")
public class Solicitud {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "hospital_id", nullable = false, updatable = false)
    private Hospital hospital;

    @Enumerated(EnumType.STRING)
    @Column(name = "componente", nullable = false, length = 16, updatable = false)
    private Componente componente;

    @Enumerated(EnumType.STRING)
    @Column(name = "grupo_abo", nullable = false, length = 2, updatable = false)
    private GrupoAbo grupoAbo;

    @Enumerated(EnumType.STRING)
    @Column(name = "factor_rh", nullable = false, length = 8, updatable = false)
    private FactorRh factorRh;

    @Enumerated(EnumType.STRING)
    @Column(name = "prioridad", nullable = false, length = 8, updatable = false)
    private PrioridadSolicitud prioridad = PrioridadSolicitud.NORMAL;

    @Column(name = "fecha_solicitud", nullable = false, updatable = false)
    private LocalDate fechaSolicitud;

    @Column(name = "cantidad", nullable = false, updatable = false)
    private int cantidad;

    @Column(name = "observaciones", length = 300, updatable = false)
    private String observaciones;

    @Column(name = "registrado_en", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime registradoEn;

    public Solicitud() {
    }

    public Long getId() {
        return id;
    }

    public Hospital getHospital() {
        return hospital;
    }

    public void setHospital(Hospital hospital) {
        this.hospital = hospital;
    }

    public Componente getComponente() {
        return componente;
    }

    public void setComponente(Componente componente) {
        this.componente = componente;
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

    public PrioridadSolicitud getPrioridad() {
        return prioridad;
    }

    public void setPrioridad(PrioridadSolicitud prioridad) {
        this.prioridad = prioridad;
    }

    public LocalDate getFechaSolicitud() {
        return fechaSolicitud;
    }

    public void setFechaSolicitud(LocalDate fechaSolicitud) {
        this.fechaSolicitud = fechaSolicitud;
    }

    public int getCantidad() {
        return cantidad;
    }

    public void setCantidad(int cantidad) {
        this.cantidad = cantidad;
    }

    public String getObservaciones() {
        return observaciones;
    }

    public void setObservaciones(String observaciones) {
        this.observaciones = observaciones;
    }

    public OffsetDateTime getRegistradoEn() {
        return registradoEn;
    }
}
