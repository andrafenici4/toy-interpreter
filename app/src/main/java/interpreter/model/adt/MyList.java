package interpreter.model.adt;

import java.util.ArrayList;
import java.util.List;

public class MyList<T> implements IList<T> {
    private final List<T> items = new ArrayList<>();

    @Override
    public synchronized void add(T item) {
        items.add(item);
    }

    @Override
    public synchronized T get(int index) {
        return items.get(index);
    }

    @Override
    public synchronized int size() {
        return items.size();
    }

    @Override
    public synchronized List<T> toList() {
        return List.copyOf(items);
    }

    @Override
    public synchronized String toString() {
        return items.toString();
    }
}
