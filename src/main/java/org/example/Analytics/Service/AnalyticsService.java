package org.example.Analytics.Service;

import org.example.Analytics.DTO.FinanceResponse;
import org.example.Analytics.DTO.IncomePointResponse;
import org.example.Analytics.DTO.SummaryResponse;
import org.example.Appointment.Entity.Appointment;
import org.example.Appointment.Entity.AppointmentStatus;
import org.example.Appointment.Entity.ClientStatus;
import org.example.Appointment.Repository.AppointmentRepository;
import org.example.Appointment.Repository.SpecialistClientRepository;
import org.example.Common.Exception.ApiException;
import org.example.Specialist.Entity.Specialist;
import org.example.Specialist.Repository.SpecialistRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class AnalyticsService {
    private final AppointmentRepository appointmentRepository;
    private final SpecialistClientRepository specialistClientRepository;
    private final SpecialistRepository specialistRepository;

    public AnalyticsService(AppointmentRepository appointmentRepository,
                            SpecialistClientRepository specialistClientRepository,
                            SpecialistRepository specialistRepository){
        this.appointmentRepository = appointmentRepository;
        this.specialistClientRepository = specialistClientRepository;
        this.specialistRepository = specialistRepository;
    }

    public SummaryResponse getSummary(UUID specialistId, LocalDate startDate, LocalDate endDate){
        Specialist specialist = specialistRepository.findById(specialistId)
                .orElseThrow(() -> new ApiException("Specialist not found", HttpStatus.NOT_FOUND));
        if(startDate.isAfter(endDate))
            throw new ApiException("Select valid period",HttpStatus.BAD_REQUEST);

        long newClients = getNewClients(specialist.getId(), startDate, endDate);
        long totalClients = specialistClientRepository.findAllBySpecialist_Id(specialist.getId()).size();
        long activeClients = getActiveClients(specialist.getId());

        long completedAppointments = getCompletedAppointment(specialist.getId(), startDate, endDate);
        BigDecimal income = getTotalIncome(specialist.getId(), startDate, endDate);

        List<IncomePointResponse> incomePoints = getIncomePoints(specialist.getId(), startDate, endDate);

        return new SummaryResponse(startDate,
                endDate,
                newClients,
                totalClients,
                activeClients,
                completedAppointments,
                income,
                incomePoints);

    }

    public FinanceResponse getFinanceReport(UUID specialistId, LocalDate startDate, LocalDate endDate){
        Specialist specialist = specialistRepository.findById(specialistId)
                .orElseThrow(() -> new ApiException("Specialist not found", HttpStatus.NOT_FOUND));
        if(startDate.isAfter(endDate))
            throw new ApiException("Select valid period",HttpStatus.BAD_REQUEST);

        List<Appointment> plannedAppointmentsList = appointmentRepository.findAllBySpecialist_IdAndStatusAndDateBetween(specialist.getId(), AppointmentStatus.PLANNED, startDate, endDate);

        List<Appointment> completedNotPaidAppointmentsList = appointmentRepository.findAllBySpecialist_IdAndStatusAndDateBetween(specialistId, AppointmentStatus.COMPLETED, startDate, endDate)
                .stream().filter(appointment -> !appointment.isPaid()).toList();
        long completedAppointments = getCompletedAppointment(specialist.getId(), startDate, endDate);
        long plannedAppointments = plannedAppointmentsList.size();
        long canceledAppointments = appointmentRepository.findAllBySpecialist_IdAndStatusAndDateBetween(specialist.getId(), AppointmentStatus.CANCELLED, startDate, endDate).size();
        long completedNotPaidAppointments = completedNotPaidAppointmentsList.size();

        BigDecimal waitingIncome = BigDecimal.valueOf(0);

        for(Appointment appointment : completedNotPaidAppointmentsList){
            waitingIncome = waitingIncome.add(appointment.getPrice());
        }
        BigDecimal income = getTotalIncome(specialist.getId(), startDate, endDate);

        List<Appointment> notPaidAppointments = plannedAppointmentsList.stream().filter(appointment -> !appointment.isPaid()).toList();
        BigDecimal expectedIncome = BigDecimal.valueOf(0);
        for(Appointment appointment : notPaidAppointments){
            expectedIncome = expectedIncome.add(appointment.getPrice());
        }
        BigDecimal totalExpectedIncome = income.add(expectedIncome).add(waitingIncome);

        return new FinanceResponse(startDate,
                endDate,
                completedAppointments,
                plannedAppointments,
                canceledAppointments,
                completedNotPaidAppointments,
                waitingIncome,
                income,
                expectedIncome,
                totalExpectedIncome);
    }

    private long getNewClients(UUID specialistId, LocalDate startDate, LocalDate endDate){
        return specialistClientRepository
                .findAllBySpecialist_Id(specialistId)
                .stream()
                .filter(client -> {
                    LocalDate createdDate = client.getCreatedAt().toLocalDate();
                    return !createdDate.isBefore(startDate)
                            && !createdDate.isAfter(endDate);
                })
                .count();
    }

    private long  getActiveClients(UUID specialistId){
        return specialistClientRepository
                .findAllBySpecialist_Id(specialistId)
                .stream()
                .filter(specialistClient ->
                        specialistClient.getStatus() == ClientStatus.ACTIVE)
                .count();
    }

    private long getCompletedAppointment(UUID specialistId, LocalDate startDate, LocalDate endDate){
        return appointmentRepository.findAllBySpecialist_IdAndStatusAndDateBetween(specialistId, AppointmentStatus.COMPLETED, startDate, endDate).size();
    }

    private BigDecimal getTotalIncome(UUID specialistId, LocalDate startDate, LocalDate endDate){
        List<Appointment> appointments = appointmentRepository.findAllBySpecialistIdAndDateBetween(specialistId, startDate, endDate)
                .stream()
                .filter(Appointment::isPaid)
                .toList();
        BigDecimal income = BigDecimal.valueOf(0);

        for(Appointment appointment : appointments){
            income = income.add(appointment.getPrice());
        }
        return income;
    }

    private List<IncomePointResponse> getIncomePoints(UUID specialistId, LocalDate startDate, LocalDate endDate){
        Map<LocalDate, BigDecimal> incomeByDate = new TreeMap<>();

        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            incomeByDate.put(date, BigDecimal.ZERO);
        }

        appointmentRepository.findAllBySpecialistIdAndDateBetween(specialistId, startDate, endDate)
                .stream()
                .filter(Appointment::isPaid)
                .forEach(appointment -> incomeByDate.merge(
                        appointment.getDate(),
                        appointment.getPrice(),
                        BigDecimal::add
                ));

        return incomeByDate.entrySet().stream()
                .map(entry -> new IncomePointResponse(entry.getKey(), entry.getValue()))
                .toList();
    }
}
