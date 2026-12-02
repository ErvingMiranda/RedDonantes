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

@Entity
@Table(name = "unidad_sanguinea")
public class UnidadSanguinea {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "donacion_id", nullable = false, updatable = false)
    private Donacion donacion;

    @Enumerated(EnumType.STRING)
    @Column(name = "componente", nullable = false, length = 16, updatable = false)
    private Componente componente;

    @Enumerated(EnumType.STRING)
    @Column(name = "grupo_abo", nullable = false, length = 2, updatable = false)
    private GrupoAbo grupoAbo;

    @Enumerated(EnumType.STRING)
    @Column(name = "factor_rh", nullable = false, length = 8, updatable = false)
    private FactorRh factorRh;

    @Column(name = "fecha_vencimiento", nullable = false, updatable = false)
    private LocalDate fechaVencimiento;

    @Enumerated(EnumType.STRING)
    @Column(name = "destino", nullable = false, length = 10)
    private DestinoUnidad destino = DestinoUnidad.DISPONIBLE;

    // Solo el identificador: la base exige con fk_unidad_solicitud que la solicitud sea del mismo componente.
    @Column(name = "solicitud_id")
    private Long solicitudId;

    @Column(name = "fecha_asignacion")
    private OffsetDateTime fechaAsignacion;

    @Column(name = "fecha_descarte")
    private OffsetDateTime fechaDescarte;

    @Column(name = "motivo_descarte", length = 200)
    private String motivoDescarte;

    public UnidadSanguinea() {
    }

    public Long getId() {
        return id;
    }

    public Donacion getDonacion() {
        return donacion;
    }

    public void setDonacion(Donacion donacion) {
        this.donacion = donacion;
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

    public LocalDate getFechaVencimiento() {
        return fechaVencimiento;
    }

    public void setFechaVencimiento(LocalDate fechaVencimiento) {
        this.fechaVencimiento = fechaVencimiento;
    }

    public DestinoUnidad getDestino() {
        return destino;
    }

    public void setDestino(DestinoUnidad destino) {
        this.destino = destino;
    }

    public Long getSolicitudId() {
        return solicitudId;
    }

    public void setSolicitudId(Long solicitudId) {
        this.solicitudId = solicitudId;
    }

    public OffsetDateTime getFechaAsignacion() {
        return fechaAsignacion;
    }

    public void setFechaAsignacion(OffsetDateTime fechaAsignacion) {
        this.fechaAsignacion = fechaAsignacion;
    }

    public OffsetDateTime getFechaDescarte() {
        return fechaDescarte;
    }

    public void setFechaDescarte(OffsetDateTime fechaDescarte) {
        this.fechaDescarte = fechaDescarte;
    }

    public String getMotivoDescarte() {
        return motivoDescarte;
    }

    public void setMotivoDescarte(String motivoDescarte) {
        this.motivoDescarte = motivoDescarte;
    }
}