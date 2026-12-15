package io.github.jvmmw.esm;

/**
 * One SCVR dialogue condition. Function codes follow OpenMW's
 * DialogueCondition enum (0..73 encoded functions, 74 global,
 * 75 local, 76 journal, 77 item, 78 dead, 79 not-id, 80
 * not-faction, 81 not-class, 82 not-race, 83 not-cell,
 * 84 not-local). Comparison is the SCVR digit: '0' equal,
 * '1' not equal, '2' greater, '3' greater-or-equal, '4' less,
 * '5' less-or-equal.
 */
public final class EsmDialCondition {
    public int function;
    public char comparison;
    public String variable = "";
    public int index;
    public float value;
    public boolean floatValue;
}
