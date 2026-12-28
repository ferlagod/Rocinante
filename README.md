<div align="center">
  
<img src="https://i.imgur.com/BR0w42y.png" width="100" alt="Logo Rocinante"/>

# Rocinante

**Un cliente Android moderno, libre y federado para BookWyrm**

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-purple.svg)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4CAF50.svg)](https://developer.android.com/jetpack/compose)

</div>

Rocinante es una aplicación nativa para Android diseñada para conectarse a cualquier instancia de **[BookWyrm](https://joinbookwyrm.com/)**, la red social de lectura basada en ActivityPub. Con Rocinante, puedes llevar tu biblioteca a todas partes y actualizar tu progreso de lectura.

Más información en **[rocinante-app.eu](https://rocinante-app.eu)**.

<br/>
<div align="center">
  <a href="https://f-droid.org/es/packages/com.ferlagod.rocinante/">
    <img src="assets/fdroid-badge-es.png" height="55" alt="Consíguelo en F-Droid"/>
  </a>
  <a href="obtainium://add/https://github.com/ferlagod/Rocinante/releases">
    <img src="assets/obtainium_badge.png" height="55" alt="Consíguelo en Obtainium"/>
  </a>
  <a href="https://play.google.com/store/apps/details?id=com.ferlagod.rocinante">
    <img alt="Disponible en Google Play" src="assets/playstore_badge.png" height="55">
  </a>
</div>

---

## 📱 Capturas de pantalla

<div align="center">
  <table>
    <tr>
      <td><img src="https://i.imgur.com/YiB61aV.png" width="250" alt="Pantalla de usuario"/></td>
      <td><img src="https://i.imgur.com/Rz6nxyO.png" width="250" alt="Mis Libros"/></td>
      <td><img src="https://i.imgur.com/F9KRRNI.png" width="250" alt="Actividad"/></td>
    </tr>
    <tr>
      <td><img src="https://i.imgur.com/sZaRpUL.png" width="250" alt="Buscar"/></td>
      <td><img src="https://i.imgur.com/coFN3Sw.png" width="250" alt="Actualizar progreso"/></td>
      <td><img src="https://i.imgur.com/SjWJLuY.png" width="250" alt="Mi Perfil"/></td>
    </tr>
  </table>
</div>

---

## ✨ Características Principales

📖 **Gestión de Estanterías**
- Organiza tus libros en estanterías personalizadas: *Leyendo*, *Por leer* y *Leídos*.
- Cambia fácilmente el estado de un libro con un solo toque.
- Filtra los leídos por año de lectura y ordénalos por fecha de inicio.
- Las estanterías grandes se cargan enteras.

📈 **Progreso de Lectura**
- Actualiza tu progreso indicando la página actual o el porcentaje leído.
- Añade comentarios y reseñas a tus actualizaciones.

📊 **Estadísticas**
- Gráficas por año y por mes, páginas leídas y nota media.
- Resumen anual para publicar en BookWyrm o compartir en otras apps.

🌐 **Línea de Tiempo (Timeline) Federada**
- Interactúa con publicaciones de tu red a través de ActivityPub.
- Da "me gusta", responde a comentarios, y lee las reseñas de otros usuarios desde la aplicación.

👥 **Perfiles y Seguidores**
- Explora los perfiles de otros lectores.
- Sigue y deja de seguir perfiles de manera rápida con listas interactivas.

🔍 **Búsqueda Avanzada y Escáner de Códigos de Barras**
- Busca libros en toda la instancia.
- Utiliza la cámara de tu móvil para escanear códigos de barras (ISBN) y encontrar rápidamente tus libros físicos.

🔔 **Recordatorios de Lectura**
- ¿Te cuesta crear el hábito? Activa notificaciones locales diarias que te recordarán amablemente continuar con tu libro actual.

🎨 **Temas de color**
- Elige entre Rocinante, Pergamino y Biblioteca, en claro y oscuro, o usa los colores de tu fondo de pantalla.
- Modo negro puro para pantallas OLED.

---

## 🛠️ Tecnologías Utilizadas

Rocinante está construido bajo los estándares más recientes de desarrollo Android:
- **Kotlin:** Lenguaje de programación principal.
- **Jetpack Compose:** Interfaz de usuario (UI) totalmente declarativa bajo los lineamientos de *Material Design 3*.
- **Corrutinas (Coroutines) y Flow:** Para un manejo asíncrono y reactivo de los datos.
- **Retrofit & OkHttp:** Para la comunicación ágil con las APIs de BookWyrm y endpoints de ActivityPub.
- **WorkManager:** Para los recordatorios diarios en segundo plano.
- **100% Internacionalizado:** Soporte integrado para 17 idiomas.

---


## 📱 Uso Básico

1. **Inicia Sesión:** Introduce la dirección de tu instancia BookWyrm (ej. `bookwyrm.social`) y tus credenciales.
2. **Explora:** La pestaña principal te mostrará la actividad reciente de a quienes sigues.
3. **Tus Libros:** Ve a la pestaña de estanterías para ver lo que estás leyendo. Pulsa sobre el widget flotante para actualizar tu página rápidamente.
4. **Escáner:** Usa la lupa del menú y presiona el icono del código de barras para añadir a tu colección el libro que tienes entre manos.

***El Objetivo Anual de Lectura se puede consultar en la app, pero no modificar: para cambiarlo, usa la web de tu instancia de BookWyrm.***

---

## 🤝 Contribuciones

Este es un proyecto impulsado por mí para la comunidad. Eres libre de informar sobre *bugs* o sugerir funcionalidades. Si deseas aportar código, ponte en contacto conmigo.

---

## ⚖️ Licencia y Aviso Legal

Este proyecto está licenciado bajo la **GNU General Public License versión 3 (GPLv3)**.
Copyright (C) 2026 ferlagod.

Consulta el archivo [LICENSE](LICENSE) completo para más detalles.


[![Apóyame en Liberapay](https://liberapay.com/assets/widgets/donate.svg)](https://liberapay.com/ferlagod./)

*Desarrollado con ❤️ y mucho café por [ferlagod](https://ferlagod.eu).*
