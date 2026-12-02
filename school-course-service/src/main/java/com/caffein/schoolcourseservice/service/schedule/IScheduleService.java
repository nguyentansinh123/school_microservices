package com.caffein.schoolcourseservice.service.schedule;

import java.util.Optional;
import com.caffein.schoolcourseservice.model.DayOfWeek;
import java.util.List;
import com.caffein.schoolcourseservice.dto.schedule.ScheduleCreateDTO;
import com.caffein.schoolcourseservice.dto.schedule.ScheduleDTO;

import java.util.UUID;

public interface IScheduleService {
    ScheduleDTO addScheduleToCourse(UUID courseId, ScheduleCreateDTO createDTO);
    ScheduleDTO updateSchedule(UUID id, ScheduleCreateDTO updateDTO);
    void deleteSchedule(UUID id);

    Optional<ScheduleDTO> findSchedule(UUID id);
    List<ScheduleDTO> courseSchedules(UUID courseId);
    List<ScheduleDTO> daySchedules(DayOfWeek day);
}
