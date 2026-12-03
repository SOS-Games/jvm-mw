package io.github.jvmmw.render;

import java.util.Arrays;

/** Growable float list. Used where boxing each sample would pause the frame. */
final class FloatBuf {
    private float[] data = new float[256];
    private int size;

    void add(float value) {
        if (size == data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
        data[size++] = value;
    }

    void add(float[] values) {
        if (size + values.length > data.length) {
            int cap = data.length;
            while (cap < size + values.length) {
                cap *= 2;
            }
            data = Arrays.copyOf(data, cap);
        }
        System.arraycopy(values, 0, data, size, values.length);
        size += values.length;
    }

    int size() {
        return size;
    }

    float get(int index) {
        return data[index];
    }

    float[] toArray() {
        return Arrays.copyOf(data, size);
    }
}
