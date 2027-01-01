package com.example.helpdesk.dto;

import com.example.helpdesk.entity.Status;
import jakarta.validation.constraints.NotNull;

public record StatusRequest(@NotNull Status status) {}
