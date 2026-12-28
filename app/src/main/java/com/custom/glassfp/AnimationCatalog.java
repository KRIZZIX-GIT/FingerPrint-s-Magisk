package com.custom.glassfp;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local registry of all animations. IDs 0-10 preserve previously saved preferences. */
public final class AnimationCatalog {
    public enum Category {
        FULLSCREEN("Полноэкранные", "Fullscreen"),
        ROM("Стили прошивок", "ROM Styles"),
        CUSTOM("Кастомные / Evolution X", "Custom / Evolution X");

        public final String ru;
        public final String en;
        Category(String ru, String en) { this.ru = ru; this.en = en; }
        public String title(boolean russian) { return russian ? ru : en; }
    }

    public static final class Entry {
        public final int id;
        public final String ru;
        public final String en;
        public final Category category;
        public final boolean fullscreen;

        Entry(int id, String ru, String en, Category category, boolean fullscreen) {
            this.id = id;
            this.ru = ru;
            this.en = en;
            this.category = category;
            this.fullscreen = fullscreen;
        }

        public String title(boolean russian) { return russian ? ru : en; }
    }

    public static final int FIRST_NEW_ID = 11;
    public static final int DEFAULT_ID = 8;

    private static final List<Entry> ENTRIES;
    static {
        List<Entry> list = new ArrayList<>();
        list.add(new Entry(0, "Совместная", "Combined", Category.CUSTOM, false));
        list.add(new Entry(1, "Во весь экран", "Full screen", Category.FULLSCREEN, true));
        list.add(new Entry(2, "Рябь воды", "Water ripple", Category.CUSTOM, false));
        list.add(new Entry(3, "Кристалл", "Crystal", Category.CUSTOM, false));
        list.add(new Entry(4, "Огонь", "Fire", Category.CUSTOM, false));
        list.add(new Entry(5, "Ветер", "Wind", Category.CUSTOM, false));
        list.add(new Entry(6, "Гравитация", "Gravity", Category.CUSTOM, false));
        list.add(new Entry(7, "Молния", "Lightning", Category.CUSTOM, false));
        list.add(new Entry(8, "Эмодзи 👻", "Emoji 👻", Category.CUSTOM, false));
        list.add(new Entry(9, "Пружина", "Spring", Category.CUSTOM, false));
        list.add(new Entry(10, "Иней", "Frost", Category.CUSTOM, false));
        list.add(new Entry(11, "Хроматическая призма", "Chromatic Prism", Category.FULLSCREEN, true));
        list.add(new Entry(12, "Варп-туннель", "Warp Tunnel", Category.FULLSCREEN, true));
        list.add(new Entry(13, "Матрица Nothing", "Nothing Matrix", Category.FULLSCREEN, true));
        list.add(new Entry(14, "Голографический скан", "Hologram Scan", Category.FULLSCREEN, true));
        list.add(new Entry(15, "Аврора на весь экран", "Fullscreen Aurora Wave", Category.FULLSCREEN, true));
        list.add(new Entry(16, "Ударная волна", "Shockwave Glass", Category.FULLSCREEN, true));
        list.add(new Entry(17, "HyperOS / MIUI Аврора", "HyperOS / MIUI Aurora", Category.ROM, false));
        list.add(new Entry(18, "MIUI Световые дуги", "MIUI Light / AOD Arcs", Category.ROM, false));
        list.add(new Entry(19, "ColorOS / OxygenOS Космос", "ColorOS / OxygenOS Cosmos", Category.ROM, false));
        list.add(new Entry(20, "OxygenOS Рябь", "OxygenOS Ripple", Category.ROM, false));
        list.add(new Entry(21, "Samsung One UI Рябь", "Samsung One UI Ripple", Category.ROM, false));
        list.add(new Entry(22, "Кибер", "Cyber", Category.CUSTOM, false));
        list.add(new Entry(23, "Цветение", "Bloom", Category.CUSTOM, false));
        list.add(new Entry(24, "Фейерверк", "Fireworks", Category.CUSTOM, false));
        list.add(new Entry(25, "Электричество", "Electronic", Category.CUSTOM, false));
        list.add(new Entry(26, "Магия", "Magic", Category.CUSTOM, false));
        list.add(new Entry(27, "Червоточина", "Wormhole", Category.CUSTOM, false));
        list.add(new Entry(28, "Сканирование", "Scan", Category.CUSTOM, false));
        list.add(new Entry(29, "Дым", "Smoke", Category.CUSTOM, false));
        list.add(new Entry(30, "Минимализм", "Simple / Minimal", Category.CUSTOM, false));
        list.add(new Entry(31, "MIUI Звёздный свет", "MIUI Starlight", Category.ROM, false));
        list.add(new Entry(32, "HyperOS Неоновый пульс", "HyperOS Neon Pulse", Category.ROM, false));
        list.add(new Entry(33, "OnePlus McLaren Варп", "OnePlus McLaren Warp", Category.ROM, false));
        list.add(new Entry(34, "ColorOS Звёздный взрыв", "ColorOS Starburst", Category.ROM, false));
        list.add(new Entry(35, "Realme Dart Charge", "Realme Dart Charge", Category.ROM, false));
        list.add(new Entry(36, "OriginOS Рябь", "OriginOS Ripple", Category.ROM, false));
        list.add(new Entry(37, "iQOO Monster Energy", "iQOO Monster Energy", Category.ROM, false));
        list.add(new Entry(38, "HarmonyOS Ореол", "HarmonyOS Halo", Category.ROM, false));
        list.add(new Entry(39, "MagicOS Призма", "MagicOS Prism Ring", Category.ROM, false));
        list.add(new Entry(40, "One UI Призматическое сияние", "One UI Prism Glow", Category.ROM, false));
        list.add(new Entry(41, "Nothing Glyph Кольцо", "Nothing Glyph Ring", Category.ROM, false));
        list.add(new Entry(42, "Солнечное затмение", "Solar Eclipse", Category.FULLSCREEN, true));
        list.add(new Entry(43, "Плазменный вихрь", "Plasma Vortex", Category.FULLSCREEN, true));
        list.add(new Entry(44, "Кибер-дождь", "Cyber Matrix Rain", Category.FULLSCREEN, true));
        list.add(new Entry(45, "Лепестки сакуры", "Sakura Petals", Category.CUSTOM, false));
        list.add(new Entry(46, "Honor Magic Аврора", "Honor Magic Aurora", Category.ROM, false));
        list.add(new Entry(47, "ROG Тактический пульс", "ROG Tactical Pulse", Category.ROM, false));
        list.add(new Entry(48, "One UI Жидкая волна", "One UI Liquid Wave", Category.ROM, false));
        list.add(new Entry(49, "Pixel Material Цветение", "Pixel Material Bloom", Category.ROM, false));
        list.add(new Entry(50, "Матрица: взрыв кода", "Matrix Code Burst", Category.FULLSCREEN, true));
        list.add(new Entry(51, "Золотая сверхновая", "Golden Supernova", Category.FULLSCREEN, true));
        list.add(new Entry(52, "Ветер сакуры", "Sakura Wind", Category.FULLSCREEN, true));
        list.add(new Entry(53, "Хроматический портал", "Chromatic Portal", Category.FULLSCREEN, true));
        list.add(new Entry(54, "HyperOS Призма", "HyperOS Prism", Category.ROM, false));
        list.add(new Entry(55, "OxygenOS Нитро", "OxygenOS Nitro", Category.ROM, false));
        list.add(new Entry(56, "Nothing Glyph Пульс", "Nothing Glyph", Category.ROM, false));
        list.add(new Entry(57, "ColorOS Нефритовая рябь", "ColorOS Jade", Category.ROM, false));
        list.add(new Entry(58, "OriginOS Кристальная вспышка", "OriginOS Crystal", Category.ROM, false));
        list.add(new Entry(59, "HarmonyOS Волна-ореол", "HarmonyOS Halo Wave", Category.ROM, false));
        list.add(new Entry(60, "RedMagic Реактор", "RedMagic Reactor", Category.ROM, false));
        list.add(new Entry(61, "Xperia Дзен-кольцо", "Xperia Zen", Category.ROM, false));
        list.add(new Entry(62, "Солнечное затмение: корона", "Solar Eclipse Corona", Category.FULLSCREEN, true));
        list.add(new Entry(63, "Взрыв туманности", "Nebula Burst", Category.FULLSCREEN, true));
        list.add(new Entry(64, "Ледяной раскол", "Ice Shatter", Category.FULLSCREEN, true));
        list.add(new Entry(65, "Расплавленное кольцо", "Molten Ring", Category.FULLSCREEN, true));
        list.add(new Entry(66, "Биолюминесценция океана", "Ocean Biolume", Category.FULLSCREEN, true));
        list.add(new Entry(67, "Лазерная сетка", "Laser Grid", Category.FULLSCREEN, true));
        list.add(new Entry(68, "Призматическая ударная волна", "Prism Shockwave", Category.FULLSCREEN, true));
        list.add(new Entry(69, "Квантовый туннель", "Quantum Tunnel", Category.FULLSCREEN, true));
        list.add(new Entry(70, "Пламя феникса", "Phoenix Flame", Category.FULLSCREEN, true));
        list.add(new Entry(71, "Изумрудный вихрь", "Emerald Vortex", Category.FULLSCREEN, true));
        list.add(new Entry(72, "Гекс-щит", "Hex Shield", Category.CUSTOM, false));
        list.add(new Entry(73, "Аудио-пульс", "Audio Pulse", Category.CUSTOM, false));
        list.add(new Entry(74, "Звёздная новая", "Starburst Nova", Category.CUSTOM, false));
        list.add(new Entry(75, "Жидкая ртуть", "Liquid Mercury", Category.CUSTOM, false));
        list.add(new Entry(76, "Кибер-прицел", "Cyber Crosshair", Category.CUSTOM, false));
        list.add(new Entry(77, "Лунная дымка", "Moonlight Mist", Category.CUSTOM, false));
        list.add(new Entry(78, "Плазменные дуги", "Plasma Arcs", Category.CUSTOM, false));
        list.add(new Entry(79, "Стеклянный хлопок", "Glass Pop", Category.CUSTOM, false));
        list.add(new Entry(80, "Flyme Ореол", "Flyme Halo", Category.ROM, false));
        list.add(new Entry(81, "Nubia Звёздная волна", "Nubia Starwave", Category.ROM, false));
        list.add(new Entry(82, "Hello UI Рябь", "Hello UI Ripple", Category.ROM, false));
        list.add(new Entry(83, "Nothing Matrix 3", "Nothing Matrix 3", Category.ROM, false));
        list.add(new Entry(84, "Pixel Tensor Сияние", "Pixel Tensor Glow", Category.ROM, false));
        list.add(new Entry(85, "S25 Звуковое кольцо", "S25 Sonic Ring", Category.ROM, false));
        list.add(new Entry(86, "Leica Блик объектива", "Leica Lens Flare", Category.ROM, false));
        list.add(new Entry(87, "OnePlus Ледяной пульс", "OnePlus Glacial", Category.ROM, false));
        list.add(new Entry(88, "iQOO Monster Молния", "iQOO Monster Bolt", Category.ROM, false));
        list.add(new Entry(89, "POCO Hyper Всплеск", "POCO Hyper Surge", Category.ROM, false));
        list.add(new Entry(90, "Сакура под луной", "Sakura Moonburst", Category.FULLSCREEN, true));
        list.add(new Entry(91, "Кибер-глитч разрыв", "Cyber Glitch Rip", Category.FULLSCREEN, true));
        list.add(new Entry(92, "Занавес авроры", "Aurora Curtain", Category.FULLSCREEN, true));
        list.add(new Entry(93, "Горизонт событий", "Event Horizon", Category.FULLSCREEN, true));
        list.add(new Entry(94, "Электрический лотос", "Electric Lotus", Category.CUSTOM, false));
        list.add(new Entry(95, "Ретро ЭЛТ-скан", "Retro CRT Scan", Category.FULLSCREEN, true));
        list.add(new Entry(96, "Витраж", "Stained Glass", Category.FULLSCREEN, true));
        list.add(new Entry(97, "Неоновое оригами", "Neon Origami", Category.CUSTOM, false));
        list.add(new Entry(98, "Метеоритный дождь", "Meteor Shower", Category.FULLSCREEN, true));
        list.add(new Entry(99, "Биолюминесцентный пульс", "Biolume Pulse", Category.CUSTOM, false));
        ENTRIES = Collections.unmodifiableList(list);
    }

    private AnimationCatalog() {}

    public static List<Entry> all() { return ENTRIES; }

    public static boolean contains(int id) {
        for (Entry e : ENTRIES) if (e.id == id) return true;
        return false;
    }

    public static Entry findById(int id) {
        for (Entry e : ENTRIES) if (e.id == id) return e;
        return ENTRIES.get(DEFAULT_ID);
    }

    public static boolean isFullscreen(int id) {
        return contains(id) && findById(id).fullscreen;
    }

    public static boolean isNewEffect(int id) {
        return id >= FIRST_NEW_ID && contains(id);
    }

    /** Returns all entries when category is null. */
    public static List<Entry> filter(Category category) {
        if (category == null) return ENTRIES;
        List<Entry> out = new ArrayList<>();
        for (Entry e : ENTRIES) if (e.category == category) out.add(e);
        return Collections.unmodifiableList(out);
    }
}
