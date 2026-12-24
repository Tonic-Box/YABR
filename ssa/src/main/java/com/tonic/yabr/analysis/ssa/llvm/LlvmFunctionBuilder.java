package com.tonic.yabr.analysis.ssa.llvm;

import java.util.ArrayList;
import java.util.List;

/**
 * Accumulates the body lines of one LLVM function and vends synthesized temporary names.
 */
final class LlvmFunctionBuilder
{

    private final List<String> lines = new ArrayList<>();
    private int tempCounter = 0;
    private int labelCounter = 0;

    /**
     * Emits a block label line, e.g. {@code B3:}.
     */
    void label(String blockLabel)
    {
        lines.add(blockLabel + ":");
    }

    /**
     * Emits an indented instruction line.
     */
    void emit(String instruction)
    {
        lines.add("  " + instruction);
    }

    /**
     * A fresh synthesized temporary register name, e.g. {@code %t0}.
     */
    String freshTemp()
    {
        return "%t" + (tempCounter++);
    }

    /**
     * A fresh synthesized block label name, e.g. {@code L0} (referenced as {@code %L0}).
     */
    String freshLabel()
    {
        return "L" + (labelCounter++);
    }

    List<String> lines()
    {
        return lines;
    }
}
