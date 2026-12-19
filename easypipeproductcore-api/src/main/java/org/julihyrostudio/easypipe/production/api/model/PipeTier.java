package org.julihyrostudio.easypipe.production.api.model;

import org.julihyrostudio.easypipe.production.api.attr.PipeAttributes;
import org.julihyrostudio.easypipe.production.api.attr.PortAttributes;

public enum PipeTier {
    COPPER(
            new PipeAttributes("easypipeproductcore:copper_pipe", 1, 0.10, 4),
            new PortAttributes(1, 20, 4, 0)
    ),
    IRON(
            new PipeAttributes("easypipeproductcore:iron_pipe", 2, 0.20, 16),
            new PortAttributes(2, 14, 16, 0)
    ),
    GOLD(
            new PipeAttributes("easypipeproductcore:gold_pipe", 3, 0.40, 32),
            new PortAttributes(3, 8, 32, 0)
    ),
    DIAMOND(
            new PipeAttributes("easypipeproductcore:diamond_pipe", 4, 0.80, 64),
            new PortAttributes(4, 4, 64, 0)
    );

    private final PipeAttributes pipeAttributes;
    private final PortAttributes defaultPortAttributes;

    PipeTier(PipeAttributes pipeAttributes, PortAttributes defaultPortAttributes) {
        this.pipeAttributes = pipeAttributes;
        this.defaultPortAttributes = defaultPortAttributes;
    }

    public PipeAttributes pipeAttributes() {
        return pipeAttributes;
    }

    public PortAttributes defaultPortAttributes() {
        return defaultPortAttributes;
    }

    public String blockName() {
        return name().toLowerCase() + "_pipe";
    }
}
