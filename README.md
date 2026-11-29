# VzEdit

Plugin para Spigot/Paper 1.18+ (Java 17). Necesario 1.16+ para colores HEX.

## Compilar
    mvn clean package
El .jar queda en `target/VzEdit.jar`. Colócalo en la carpeta `plugins/`.

## Uso
- `/vzedit open [pagina]`  -> abre el cofre (6 filas, 45 espacios de items + fila de navegación)
- Coloca items normalmente. Se guardan solos en `plugins/VzEdit/data.yml`.
- Desde consola (o con permiso vzedit.admin):
    /vzedit list 1
    /vzedit setname 1 3 &#FF0000Espada Legendaria
    /vzedit setlore 1 3 &7Línea uno | &aLínea dos | &#00AAFFLínea tres
    /vzedit addlore 1 3 &eOtra línea
    /vzedit color 1 3 #FF0000 lore     (pinta TODO el lore de rojo)
    /vzedit color 1 3 #00FF00 all      (nombre + lore)
    /vzedit colorpage 1 #FFAA00 lore   (toda la página)
    /vzedit reload
- Abre el cofre y saca el item con el nombre/lore nuevo.

Permisos: vzedit.use (abrir) / vzedit.admin (editar). Default: op.
