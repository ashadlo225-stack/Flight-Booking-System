package com.flight.flight.service;

import com.flight.flight.dto.WeeklyScheduleRequest;
import com.flight.flight.dto.WeeklyScheduleResponse;

import java.util.List;

public interface WeeklyScheduleService {
    WeeklyScheduleResponse createSchedule(WeeklyScheduleRequest request);
    List<WeeklyScheduleResponse> getAllSchedules();
    WeeklyScheduleResponse getScheduleById(Long id);
    WeeklyScheduleResponse updateSchedule(Long id, WeeklyScheduleRequest request);
    void deleteSchedule(Long id);
    int generateFlightsForSchedule(Long scheduleId);
    WeeklyScheduleResponse updateScheduleStatus(Long id, String status);
}
