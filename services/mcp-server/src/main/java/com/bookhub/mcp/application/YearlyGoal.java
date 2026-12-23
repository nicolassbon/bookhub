package com.bookhub.mcp.application;

public record YearlyGoal(
    int year, int targetBooks, int completedBooks, String status, Integer progressPercentage) {}
