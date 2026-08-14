package io.github.lijinhong11.entityengine.core.config.load;

import io.github.lijinhong11.entityengine.core.config.SkillLineParser;
import io.github.lijinhong11.entityengine.core.model.BossBarDefinition;
import io.github.lijinhong11.entityengine.core.model.EquipmentDefinition;
import io.github.lijinhong11.entityengine.core.model.MobDefinition;
import io.github.lijinhong11.entityengine.core.model.TriggeredSkill;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.EquipmentSlot;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

final class MobConfigParser {
    private final SkillLineParser lines;

    MobConfigParser(SkillLineParser lines) {
        this.lines = lines;
    }

    MobDefinition parse(String id, ValueReader reader) {
        reader.onlyKeys("type", "display", "health", "damage", "options", "equipment", "boss-bar", "drops", "skills");
        EntityType type = reader.enumValue("type", EntityType.class, null);
        if (type == null) throw ValueReader.fail(reader.path("type"), "Required value is missing");
        String display = reader.string("display", id);
        double health = reader.number("health", 20, 0);
        if (health == 0) throw ValueReader.fail(reader.path("health"), "Value must be positive");
        double damage = reader.number("damage", 0, 0);

        MobDefinition.Options options = new MobDefinition.Options(true, false, false, false, false);
        if (reader.has("options")) {
            ValueReader value = reader.section("options");
            value.onlyKeys("ai", "invincible", "silent", "prevent-other-drops", "always-show-name");
            options = new MobDefinition.Options(value.bool("ai", true), value.bool("invincible", false),
                    value.bool("silent", false), value.bool("prevent-other-drops", false),
                    value.bool("always-show-name", false));
        }

        Map<EquipmentSlot, EquipmentDefinition.ItemSpec> equipment = new EnumMap<>(EquipmentSlot.class);
        List<String> equipmentLines = reader.strings("equipment");
        for (int i = 0; i < equipmentLines.size(); i++) {
            String path = reader.path("equipment") + "[" + i + "]";
            String[] tokens = equipmentLines.get(i).split("\\s+");
            if (tokens.length != 2 && tokens.length != 3) throw ValueReader.fail(path, "Expected ITEM [amount] SLOT");
            int amount = 1;
            if (tokens.length == 3) {
                try { amount = Integer.parseInt(tokens[1]); }
                catch (NumberFormatException exception) { throw ValueReader.fail(path, "Invalid item amount: " + tokens[1]); }
                if (amount <= 0) throw ValueReader.fail(path, "Item amount must be positive");
            }
            EquipmentSlot slot;
            try { slot = EquipmentSlot.valueOf(tokens[tokens.length - 1].toUpperCase(Locale.ROOT).replace('-', '_')); }
            catch (IllegalArgumentException exception) { throw ValueReader.fail(path, "Unknown equipment slot: " + tokens[tokens.length - 1]); }
            if (equipment.putIfAbsent(slot, new EquipmentDefinition.ItemSpec(tokens[0], amount)) != null) {
                throw ValueReader.fail(path, "Duplicate equipment slot: " + slot);
            }
        }

        BossBarDefinition bossBar = new BossBarDefinition(false, display, BarColor.WHITE, BarStyle.SOLID, 32);
        if (reader.has("boss-bar")) {
            ValueReader value = reader.section("boss-bar");
            value.onlyKeys("enabled", "title", "color", "style", "range");
            bossBar = new BossBarDefinition(value.bool("enabled", false), value.string("title", display),
                    value.enumValue("color", BarColor.class, BarColor.WHITE),
                    value.enumValue("style", BarStyle.class, BarStyle.SOLID), value.number("range", 32, 0));
        }

        List<TriggeredSkill> skills = new ArrayList<>();
        List<String> skillLines = reader.strings("skills");
        for (int i = 0; i < skillLines.size(); i++) {
            String path = reader.path("skills") + "[" + i + "]";
            try {
                SkillLineParser.ParsedSkillLine parsed = lines.parse(skillLines.get(i));
                if (!(parsed.mechanic().name().equalsIgnoreCase("skill")
                        || parsed.mechanic().name().equalsIgnoreCase("ee:skill"))
                        || !parsed.mechanic().args().containsKey("s")) {
                    throw new IllegalArgumentException("Mob bindings must use skill{s=ID} or ee:skill{s=ID}");
                }
                if (parsed.trigger().isEmpty()) throw new IllegalArgumentException("Mob skill binding requires a trigger");
                SkillLineParser.TriggerSpec trigger = parsed.trigger().get();
                if (trigger.type() == TriggeredSkill.TriggerType.TIMER
                        && trigger.intervalTicks().orElse(0) <= 0) {
                    throw new IllegalArgumentException("TIMER interval must be positive");
                }
                skills.add(new TriggeredSkill(trigger.type(), parsed.mechanic().args().get("s"), parsed.targeter(),
                        parsed.chance(), trigger.intervalTicks(), parsed.conditions()));
            } catch (IllegalArgumentException exception) {
                throw ValueReader.fail(path, exception.getMessage());
            }
        }
        return new MobDefinition(id, type, display, health, damage, options,
                new EquipmentDefinition(equipment), bossBar, reader.strings("drops"), skills);
    }
}
