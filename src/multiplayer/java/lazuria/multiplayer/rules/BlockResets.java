package lazuria.multiplayer.rules;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.ListIterator;

/**
 * The blocks a joined client set by itself and takes back unless the host says the same (rule {@code guest.block-resets}).
 * The game keeps them in a linked list and asks for each by its place, on each block the host sends and in each tick: the
 * square of their number. A few hundred are nothing; Millenaire's wand founds a village in the client too, 37,500 blocks,
 * and the client stood still for good. This is the same list, each place found at once.
 */
public final class BlockResets extends LinkedList<Object> {
    private static final long serialVersionUID = 1L;
    private final ArrayList<Object> held;

    public BlockResets(Collection<?> before) {
        held = new ArrayList<>(before);
    }

    @Override
    public int size() {
        return held.size();
    }

    @Override
    public Object get(int at) {
        return held.get(at);
    }

    @Override
    public Object set(int at, Object reset) {
        return held.set(at, reset);
    }

    @Override
    public boolean add(Object reset) {
        return held.add(reset);
    }

    @Override
    public void add(int at, Object reset) {
        held.add(at, reset);
    }

    @Override
    public boolean addAll(Collection<?> more) {
        return held.addAll(more);
    }

    @Override
    public Object remove(int at) {
        return held.remove(at);
    }

    @Override
    public boolean remove(Object reset) {
        return held.remove(reset);
    }

    @Override
    public void clear() {
        held.clear();
    }

    @Override
    public int indexOf(Object reset) {
        return held.indexOf(reset);
    }

    @Override
    public boolean contains(Object reset) {
        return held.contains(reset);
    }

    @Override
    public Iterator<Object> iterator() {
        return held.iterator();
    }

    @Override
    public ListIterator<Object> listIterator(int at) {
        return held.listIterator(at);
    }

    @Override
    public Object[] toArray() {
        return held.toArray();
    }
}
