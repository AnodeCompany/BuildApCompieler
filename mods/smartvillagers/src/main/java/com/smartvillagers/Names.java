package com.smartvillagers;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.Villager;

import java.util.Map;

public final class Names {
    private static final String[] MALE = {"Иван", "Пётр", "Алексей", "Дмитрий", "Николай", "Фёдор", "Степан", "Григорий",
            "Василий", "Михаил", "Борис", "Ярослав", "Тимофей", "Егор", "Савелий", "Матвей", "Никита", "Захар"};
    private static final String[] FEMALE = {"Анна", "Мария", "Ольга", "Елена", "Дарья", "Василиса", "Марфа", "Алёна",
            "Полина", "Варвара", "Ксения", "Софья", "Агата", "Любава", "Злата", "Вера", "Надежда", "Милана"};
    private static final String[] SURNAME = {"Кузнецов", "Мельников", "Гончаров", "Рыбаков", "Плотников", "Пастухов",
            "Каменев", "Бондарев", "Ткачёв", "Хлебников", "Лесников", "Колесников", "Медведев", "Соколов"};

    private static final Map<String, String> PROF = Map.ofEntries(
            Map.entry("none", "Безработный"), Map.entry("nitwit", "Бездельник"),
            Map.entry("farmer", "Фермер"), Map.entry("librarian", "Библиотекарь"),
            Map.entry("armorer", "Бронник"), Map.entry("butcher", "Мясник"),
            Map.entry("cartographer", "Картограф"), Map.entry("cleric", "Священник"),
            Map.entry("fisherman", "Рыбак"), Map.entry("fletcher", "Мастер луков"),
            Map.entry("leatherworker", "Кожевник"), Map.entry("mason", "Каменщик"),
            Map.entry("shepherd", "Пастух"), Map.entry("toolsmith", "Инструментальщик"),
            Map.entry("weaponsmith", "Оружейник"));

    public static String randomName(RandomSource r) {
        boolean female = r.nextBoolean();
        String first = female ? FEMALE[r.nextInt(FEMALE.length)] : MALE[r.nextInt(MALE.length)];
        String last = SURNAME[r.nextInt(SURNAME.length)];
        return first + " " + (female ? last + "а" : last);
    }

    public static String profession(Villager v) {
        if (v.isBaby()) return "Ребёнок";
        String key = v.getVillagerData().getProfession().name();
        return PROF.getOrDefault(key, key);
    }
}
