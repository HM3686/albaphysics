# Alba Physics (Forge 1.16.5)

Dos efectos en un solo mod (solo cliente):
1. **Items realistas**: los items soltados giran en el aire, aterrizan y se quedan apoyados en el suelo
   (los items planos tumbados, los bloques de pie), sin flotar ni girar solos. Los stacks se ven como
   montoncitos y en el agua flotan balanceandose.
2. **Capas con fisica de tela**: la capa es una tela simulada. Ondea y se levanta al correr, flota como
   mojada en el agua (y pesa mas un rato despues de salir), y al volar se estira hacia atras.

## Como obtener el .jar (sin instalar nada)
1. Crea un repositorio nuevo en github.com (privado o publico).
2. Sube TODO el contenido de esta carpeta (incluida la carpeta oculta `.github`).
3. Abre la pestana **Actions**, entra a "Compilar mod" y espera ~3-5 minutos.
4. Baja el archivo `albaphysics-mod` (adentro esta el .jar).
5. Copia `albaphysics-1.16.5-1.0.0.jar` a `.minecraft/mods` (Forge 1.16.5; compatible con OptiFine).

## Compilar en tu PC (opcional)
Necesitas JDK 8 (Temurin 8). En esta carpeta: `gradlew build` (Windows: `gradlew.bat build`).
El .jar queda en `build/libs/`.

## Teclas (se cambian en Controles > Alba Physics)
- **J**: activar / desactivar items realistas.
- **K**: activar / desactivar fisica de capas.

## Configuracion
Archivo `.minecraft/config/albaphysics-client.toml`: velocidad de giro de items, montoncitos,
fuerza del viento, flotacion en agua, detalle de la capa (`segments`) y distancia de simulacion.
