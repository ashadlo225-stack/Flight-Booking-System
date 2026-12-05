package com.flight.tracking.dto;

import jakarta.validation.constraints.NotBlank;

public class GateUpdateDTO {

    @NotBlank(message = "Gate is required")
    private String gate;

    private String terminal;

    public GateUpdateDTO() {
    }

    public String getGate() {
        return gate;
    }

    public void setGate(String gate) {
        this.gate = gate;
    }

    public String getTerminal() {
        return terminal;
    }

    public void setTerminal(String terminal) {
        this.terminal = terminal;
    }
}
