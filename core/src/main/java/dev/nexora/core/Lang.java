package dev.nexora.core;

import java.util.HashMap;
import java.util.Map;

/** Interface translations. The English string is the key; missing entries fall back to English. */
public final class Lang {
    private final Preferences prefs;
    private final Map<String, String[]> table = new HashMap<>();

    Lang(Preferences prefs) {
        this.prefs = prefs;
        put("Home", "Inicio", "Главная"); put("Combat", "Combate", "Бой"); put("Movement", "Movimiento", "Движение");
        put("Visuals", "Visuales", "Визуалы"); put("Player", "Jugador", "Игрок"); put("World", "Mundo", "Мир");
        put("HUD", "HUD", "HUD"); put("Skin", "Aspecto", "Скин"); put("Friends", "Amigos", "Друзья"); put("Settings", "Ajustes", "Настройки");
        put("Search modules and settings", "Buscar módulos y ajustes", "Поиск модулей и настроек");
        put("No results", "Sin resultados", "Ничего не найдено");
        put("Appearance", "Apariencia", "Внешний вид"); put("Sound", "Sonido", "Звук"); put("Controls", "Controles", "Управление");
        put("Configuration", "Configuración", "Конфигурация");
        put("Language", "Idioma", "Язык"); put("Accent color", "Color de acento", "Цвет акцента"); put("Theme", "Tema", "Тема");
        put("UI scale", "Escala de interfaz", "Масштаб интерфейса"); put("Background blur", "Desenfoque de fondo", "Размытие фона");
        put("UI sounds", "Sonidos de interfaz", "Звуки интерфейса"); put("Volume", "Volumen", "Громкость");
        put("Open / close NEXORA", "Abrir / cerrar NEXORA", "Открыть / закрыть NEXORA");
        put("Open HUD editor", "Abrir editor HUD", "Открыть редактор HUD"); put("Module keybinds", "Teclas de módulos", "Клавиши модулей");
        put("Saved in", "Guardado en", "Папка сохранения"); put("Open config folder", "Abrir carpeta", "Открыть папку");
        put("Copy path", "Copiar ruta", "Копировать путь");
        put("Hide HUD under F3 text", "Ocultar HUD con texto F3", "Скрывать HUD при F3");
        put("Save", "Guardar", "Сохранить"); put("Reload", "Recargar", "Загрузить"); put("Reset all", "Restablecer", "Сбросить всё");
        put("Confirm?", "¿Seguro?", "Точно?"); put("Create", "Crear", "Создать");
        put("Delete", "Eliminar", "Удалить"); put("New profile name", "Nombre del perfil", "Имя профиля");
        put("Active", "Activo", "Активен"); put("Load", "Cargar", "Загрузить");
        put("Session", "Sesión", "Сессия"); put("Today", "Hoy", "Сегодня"); put("Streak", "Racha", "Серия"); put("days", "días", "дн."); put("day", "día", "дн.");
        put("Modules", "Módulos", "Модули"); put("Active modules", "Módulos activos", "Активные модули");
        put("No modules enabled", "Ningún módulo activo", "Нет активных модулей");
        put("Manage profiles", "Gestionar perfiles", "Профили"); put("Auto-save on", "Autoguardado", "Автосохранение");
        put("View friends", "Ver amigos", "Все друзья"); put("No friends added", "Sin amigos", "Нет друзей");
        put("Customize", "Personalizar", "Настроить"); put("elements enabled", "elementos activos", "элементов включено");
        put("Edit HUD", "Editar HUD", "Редактор HUD"); put("Add", "Añadir", "Добавить"); put("Remove", "Quitar", "Удалить");
        put("Player name", "Nombre de jugador", "Имя игрока"); put("On this server", "En este servidor", "На этом сервере");
        put("Not on this server", "No está en este servidor", "Не на этом сервере");
        put("Theme color", "Color del tema", "Цвет темы"); put("Press a key (Esc clears)", "Pulsa una tecla (Esc borra)", "Нажмите клавишу (Esc — сброс)");
        put("Outer skin layer", "Capa exterior", "Внешний слой"); put("Copy username", "Copiar nombre", "Копировать имя");
        put("Done", "Listo", "Готово"); put("Reset position", "Restablecer posición", "Сбросить позицию");
        put("Elements", "Elementos", "Элементы");
        put("Nothing to lower: already at these values", "Nada que reducir: ya está así", "Уже стоят эти значения");
        put("Video settings changed", "Ajustes de vídeo cambiados", "Изменено настроек графики");
        put("Paused", "En pausa", "Пауза"); put("Connecting...", "Conectando...", "Подключение...");
        put("Nothing playing", "No suena nada", "Ничего не играет");
        put("Can't read Spotify", "No se puede leer Spotify", "Нет доступа к Spotify");
        put("Needs Windows 10 or newer", "Requiere Windows 10 o posterior", "Нужна Windows 10 или новее");
        put("Allow control of Spotify in macOS", "Permite controlar Spotify en macOS", "Разрешите управление Spotify в macOS");
        put("Phones cannot share Spotify with the game", "Los móviles no pueden compartir Spotify con el juego", "Телефон не может передать Spotify в игру");
        put("Install playerctl to use this", "Instala playerctl para usarlo", "Установите playerctl");
        put("modules active", "módulos activos", "модулей включено");
                put("Crosshair", "Mira", "Прицел"); put("Use my crosshair", "Usar mi mira", "Использовать мой прицел");
        put("Draw your crosshair", "Dibuja tu mira", "Нарисуйте прицел"); put("Preview", "Vista previa", "Просмотр");
        put("Mirror drawing", "Dibujo simétrico", "Симметрия"); put("Clear drawing", "Borrar dibujo", "Очистить");
        put("Copy this into your own slot to edit it:", "Cópiala a tu ranura para editarla:", "Скопируйте в свой слот для правки:");
        put("Slot", "Ranura", "Слот"); put("Replace?", "¿Reemplazar?", "Заменить?");
        put("Bitcoin Larp", "Bitcoin Larp", "Bitcoin Larp"); put("Menu color", "Color del menú", "Цвет меню");
        put("Extras", "Extras", "Прочее"); put("You", "Tú", "Вы"); put("Ping", "Ping", "Пинг"); put("Profile", "Perfil", "Профиль");
        put("closes", "cierra", "закрывает"); put("Enabled", "Activado", "Включено"); put("Disabled", "Desactivado", "Выключено");
        put("All on", "Activar todo", "Включить всё"); put("All off", "Apagar todo", "Выключить всё");
        put("Pretend only: no real money, market or mining", "Solo de mentira: sin dinero, mercado ni minería reales",
                "Всё понарошку: без настоящих денег, рынка и майнинга");
        put("Low", "Mín.", "Мин."); put("Average", "Media", "Среднее"); put("High", "Máx.", "Макс."); put("Connection", "Conexión", "Подключение");
        put("Not working: the game's fog hook did not connect", "No funciona: no se conectó el enganche de niebla",
                "Не работает: хук тумана не подключился");
        put("Rainbow", "Arcoíris", "Радуга");
        put("Elimination bonus", "Bono por eliminación", "Бонус за победу"); put("Surprise pay day", "Pago sorpresa", "Внезапная выплата");
        put("Pretend block mined", "Bloque de mentira minado", "Добыт понарошку блок");
    }

    private void put(String en, String es, String ru) { table.put(en, new String[]{es, ru}); }

    public String t(String en) {
        String[] v = table.get(en);
        if (v == null) return en;
        String language = prefs.language.value;
        return language.equals("Español") ? v[0] : language.equals("Русский") ? v[1] : en;
    }
}
