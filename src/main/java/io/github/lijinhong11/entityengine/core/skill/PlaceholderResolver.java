package io.github.lijinhong11.entityengine.core.skill;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves skill placeholders against current execution state. */
public final class PlaceholderResolver {
    private static final Pattern VARIABLE = Pattern.compile("<var\\.([^>]+)>", Pattern.CASE_INSENSITIVE);

    public String resolve(String text, SkillContext context) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(context, "context");
        String result = text
                .replace("<caster.name>", name(context.caster()))
                .replace("<target.name>", name(context.target()))
                .replace("<trigger.name>", name(context.trigger()))
                .replace("<skill.id>", context.invocation().skillId());
        Matcher matcher = VARIABLE.matcher(result);
        StringBuilder resolved = new StringBuilder();
        while (matcher.find()) {
            Object value = context.variables().get(matcher.group(1));
            matcher.appendReplacement(resolved, Matcher.quoteReplacement(value == null ? "" : value.toString()));
        }
        matcher.appendTail(resolved);
        Entity legacy = context.target() instanceof Player ? context.target() : context.caster();
        return resolved.toString().replace("%player%", legacy instanceof Player ? legacy.getName() : "");
    }

    private static String name(Entity entity) {
        return entity == null ? "" : entity.getName();
    }
}
