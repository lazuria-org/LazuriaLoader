package lazuria.multiplayer.rules;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import lazuria.core.WeakIdentities;

/**
 * Guest: the numbers the host last told of a machine, kept as long as this client has it (rule
 * {@code guest.told-numbers}). A number that its save data leaves out is told as it changes and no more, so one that was set
 * once was lost as the client built the machine anew from newer save data: the bar of a coke oven went by the time every
 * oven starts with.
 */
public final class ToldNumbers<B> {
    private final WeakIdentities<B, Map<Field, Object>> told = new WeakIdentities<>();

    /** The host told that field of the machine. A flag is no number: a machine sets some up for itself on each side. */
    public void told(B machine, Field field, Object value) {
        if (field.getType().isPrimitive() && field.getType() != boolean.class) {
            told.getOrCreate(machine, HashMap::new).put(field, value);
        }
    }

    /** Whether any was told of it. */
    public boolean any(B machine) {
        return told.get(machine) != null;
    }

    /**
     * Lays them on the one that takes the machine's place, before that reads its save data: what the save data carries is
     * newer and wins, and the rest stays as told.
     */
    public void lay(B machine, B anew) {
        Map<Field, Object> numbers = told.get(machine);
        if (numbers == null || anew.getClass() != machine.getClass()) {
            return;
        }
        told.put(anew, numbers);
        numbers.forEach((field, value) -> {
            try {
                field.set(anew, value);
            } catch (IllegalAccessException error) {
                throw new IllegalStateException(error);
            }
        });
    }
}
