package com.tonic.yabr.analysis.instrumentation.hook;

import com.tonic.yabr.analysis.instrumentation.HookDescriptor;
import com.tonic.yabr.analysis.instrumentation.InstrumentationTarget;
import com.tonic.yabr.analysis.instrumentation.filter.InstrumentationFilter;

import java.util.List;

/**
 * Base interface for all hook configurations.
 */
public interface Hook
{

    /**
     * @return the target type of this hook
     */
    InstrumentationTarget getTarget();

    /**
     * @return the hook method descriptor
     */
    HookDescriptor getHookDescriptor();

    /**
     * @return the filters determining where this hook applies
     */
    List<InstrumentationFilter> getFilters();

    /**
     * @return true if this hook is enabled
     */
    boolean isEnabled();

    /**
     * Gets the priority for ordering multiple hooks at the same point.
     *
     * @return the ordering priority
     */
    default int getPriority()
    {
        return 100;
    }
}
