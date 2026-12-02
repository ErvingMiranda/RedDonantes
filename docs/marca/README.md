# Identidad visual de Flevia

<img src="flevia-logo.png" alt="Flevia. Cada donación, una conexión" width="260">

**Flevia** es el nombre de producto; `RedDonantes` sigue siendo el nombre técnico del repositorio, los paquetes, la base de datos y la unidad de persistencia.

**Lema:** «Cada donación, una conexión».

## Concepto

Se exploraron dos direcciones:

1. **F-vía (elegida).** La letra F trazada como una vía que se ramifica, igual que un vaso sanguíneo. Cada rama termina en un nodo: una persona, una unidad, un hospital. Se lee bien a 16 px, no depende de la gota con cruz típica del sector y une lo humano (el trazo continuo y redondeado) con lo tecnológico (los nodos conectados).
2. **Gotas enlazadas.** Dos gotas que se entrelazan como un eslabón. Se descartó porque a tamaños pequeños pierde la forma y queda demasiado cerca de la iconografía médica habitual.

## Archivos

| Pieza | SVG editable | PNG transparente |
| --- | --- | --- |
| Logotipo principal (símbolo, nombre y lema) | [`flevia-logo.svg`](flevia-logo.svg) | [`flevia-logo.png`](flevia-logo.png) |
| Logotipo horizontal | [`flevia-horizontal.svg`](flevia-horizontal.svg) | [`flevia-horizontal.png`](flevia-horizontal.png) |
| Isotipo | [`flevia-isotipo.svg`](flevia-isotipo.svg) | [`flevia-isotipo.png`](flevia-isotipo.png) |
| Versión monocromática | `flevia-*-mono.svg` | `flevia-*-mono.png` |
| Versión para fondos oscuros | `flevia-*-inverso.svg` | `flevia-*-inverso.png` |
| Ícono de aplicación | [`flevia-icono.svg`](flevia-icono.svg) | [`flevia-icono.png`](flevia-icono.png) y [`flevia.ico`](flevia.ico) (16–256 px) |

Los SVG usan texto real con la familia Segoe UI Semibold, así que el nombre se puede editar; los PNG se exportaron desde esos SVG con Chrome en Windows. Si se edita un SVG, hay que volver a exportar su PNG.

En la aplicación: `img/flevia-isotipo-inverso.png` (barra lateral), `img/flevia-icono-{16,32,48,256}.png` (ventana) y `img/marca-informes.png` (los tres PDF, mediante `MarcaInformes`).

## Paleta

Las variables web están en [`flevia.css`](flevia.css); la presentación las importa.

| Color | Hex | Uso |
| --- | --- | --- |
| Granate | `#8C1D35` | Tallo del isotipo, títulos de acento, botón principal |
| Rojo suave | `#D6506A` | Rama del isotipo, trazos y progreso |
| Verde azulado | `#157A7A` | Nodos, enlaces y detalles técnicos |
| Grafito | `#1E222B` | Barra lateral de la aplicación y placa del ícono |
| Tinta | `#1C2230` | Texto principal |
| Fondo cálido | `#F7F6F3` | Fondo de la presentación |

Sobre fondos oscuros, el isotipo usa `#F0788C`, `#F6A5B3` y `#4FC3BB`. Los colores funcionales de la aplicación (avisos, errores, estados de las etiquetas) no cambian: la marca se limita a la identidad para que la interfaz no se vuelva más roja ni pierda contraste.

## Uso

- Deja alrededor del símbolo un margen libre de al menos la mitad de su ancho.
- No cambies los colores de las ramas ni separes los nodos del trazo.
- Sobre fotos o fondos con mucho detalle, usa la versión monocromática.
- No uses la marca para sugerir una certificación clínica ni un convenio con instituciones reales.
