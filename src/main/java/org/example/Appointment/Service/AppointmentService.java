
package org.example.Appointment.Service;

import org.example.Appointment.DTO.*;
import org.example.Appointment.Entity.*;
import org.example.Appointment.Repository.AppointmentRepository;
import org.example.Appointment.Repository.SpecialistClientRepository;
import org.example.Client.Entity.Client;
import org.example.Client.Repository.ClientRepository;
import org.example.Common.Exception.ApiException;
import org.example.GoogleCalendar.Entity.GoogleCalendarOperation;
import org.example.GoogleCalendar.Entity.GoogleCalendarOutbox;
import org.example.GoogleCalendar.Repository.GoogleCalendarConnectionRepository;
import org.example.GoogleCalendar.Repository.GoogleCalendarOutboxRepository;
import org.example.Service.Repository.ServiceRepository;
import org.example.Specialist.Entity.ClientCard;
import org.example.Specialist.Entity.ClientCardTemplate;
import org.example.Specialist.Entity.Specialist;
import org.example.Specialist.Entity.SpecialistSettings;
import org.example.Specialist.Repository.ClientCardRepository;
import org.example.Specialist.Repository.ClientCardTemplateRepository;
import org.example.Specialist.Repository.SpecialistRepository;
import org.example.Specialist.Repository.SpecialistSettingRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

@Service
public class AppointmentService {

    private final AppointmentRepository appointmentRepository;
    private final SpecialistRepository specialistRepository;
    private final SpecialistSettingRepository specialistSettingRepository;
    private final ClientRepository clientRepository;
    private final AvailabilityService availabilityService;
    private final ServiceRepository serviceRepository;
    private final SpecialistClientRepository specialistClientRepository;
    private final ClientCardRepository clientCardRepository;
    private final ClientCardTemplateRepository clientCardTemplateRepository;

    private final GoogleCalendarOutboxRepository googleCalendarOutboxRepository;
    private final GoogleCalendarConnectionRepository googleCalendarConnectionRepository;

    private final ApplicationEventPublisher events;

    public AppointmentService(
            AppointmentRepository appointmentRepository,
            SpecialistRepository specialistRepository,
            SpecialistSettingRepository specialistSettingRepository,
            ClientRepository clientRepository,
            AvailabilityService availabilityService,
            ServiceRepository serviceRepository,
            SpecialistClientRepository specialistClientRepository,
            GoogleCalendarOutboxRepository googleCalendarOutboxRepository,
            GoogleCalendarConnectionRepository googleCalendarConnectionRepository,
            ClientCardRepository clientCardRepository,
            ClientCardTemplateRepository clientCardTemplateRepository,
            ApplicationEventPublisher events
    ) {
        this.appointmentRepository = appointmentRepository;
        this.specialistRepository = specialistRepository;
        this.specialistSettingRepository = specialistSettingRepository;
        this.clientRepository = clientRepository;
        this.availabilityService = availabilityService;
        this.serviceRepository = serviceRepository;
        this.specialistClientRepository = specialistClientRepository;
        this.googleCalendarOutboxRepository = googleCalendarOutboxRepository;
        this.googleCalendarConnectionRepository = googleCalendarConnectionRepository;
        this.clientCardRepository = clientCardRepository;
        this.clientCardTemplateRepository = clientCardTemplateRepository;
        this.events = events;
    }

    // =========================================================
    // GOOGLE CALENDAR OUTBOX
    // =========================================================

    private void enqueueGoogleCalendarSync(
            Appointment appointment,
            GoogleCalendarOperation operation
    ) {
        UUID specialistId = appointment.getSpecialist().getId();

        // No Google connection means there is nothing to synchronize.
        if (!googleCalendarConnectionRepository.existsBySpecialistId(specialistId)) {
            return;
        }

        GoogleCalendarOutbox task = GoogleCalendarOutbox.builder()
                .appointmentId(appointment.getId())
                .specialistId(specialistId)
                .operation(operation)
                .build();

        googleCalendarOutboxRepository.save(task);
    }

    // =========================================================
    // CREATE APPOINTMENTS
    // =========================================================

    @Transactional
    public ClientAppointmentResponse createAppointmentByClient(
            String slug,
            CreateAppointmentRequest request
    ) {
        Appointment appointment = createAppointmentInternal(
                slug,
                request,
                BookingSource.CLIENT
        );

        Long chatId = appointment.getSpecialist().getTelegramChatId();
        if (chatId != null) {
            events.publishEvent(new AppointmentCreatedEventForTg(
                    chatId,
                    appointment.getClient().getName(),
                    appointment.getClient().getNickname(),
                    appointment.getService().getServiceName(),
                    DateTimeFormatter.ofPattern("dd.MM.yyyy").format(appointment.getDate()),
                    DateTimeFormatter.ofPattern("HH:mm").format(appointment.getStartTime()),
                    DateTimeFormatter.ofPattern("HH:mm").format(appointment.getEndTime())));
        }

        enqueueGoogleCalendarSync(
                appointment,
                GoogleCalendarOperation.UPSERT
        );

        return toClientAppointmentResponse(appointment);
    }

    @Transactional
    public SpecialistAppointmentDetails createAppointmentBySpecialist(
            UUID specialistId,
            CreateAppointmentRequest request
    ) {
        Specialist specialist = specialistRepository.findById(specialistId)
                .orElseThrow(() -> new ApiException(
                        "Specialist not found",
                        HttpStatus.NOT_FOUND
                ));

        Appointment appointment = createAppointmentInternal(
                specialist.getSlug(),
                request,
                BookingSource.SPECIALIST
        );

        enqueueGoogleCalendarSync(
                appointment,
                GoogleCalendarOperation.UPSERT
        );

        return toAppointmentDetails(appointment);
    }

    // =========================================================
    // COMPLETE APPOINTMENT
    // =========================================================

    @Transactional
    public SpecialistAppointmentDetails toggleCompleteAppointment(
            UUID specialistId,
            UUID appointmentId
    ) {
        Appointment appointment = appointmentRepository
                .findByIdAndSpecialistId(appointmentId, specialistId)
                .orElseThrow(() -> new ApiException(
                        "Appointment not found",
                        HttpStatus.NOT_FOUND
                ));

        switch (appointment.getStatus()) {
            case COMPLETED -> appointment.setStatus(AppointmentStatus.PLANNED);
            case PLANNED -> appointment.setStatus(AppointmentStatus.COMPLETED);
            default -> {
            }
        }

        return toAppointmentDetails(appointment);
    }

    // =========================================================
    // GET APPOINTMENTS
    // =========================================================

    @Transactional(readOnly = true)
    public List<SpecialistAppointmentSummary> getAllAppointmentsForSpecialist(
            UUID specialistId,
            LocalDate startDate,
            LocalDate endDate
    ) {
        Specialist specialist = specialistRepository.findById(specialistId)
                .orElseThrow(() -> new ApiException(
                        "Specialist not found",
                        HttpStatus.NOT_FOUND
                ));

        List<Appointment> appointments =
                appointmentRepository.findAllBySpecialistIdAndDateBetween(
                        specialist.getId(),
                        startDate,
                        endDate
                );

        return appointments.stream()
                .map(this::toSpecialistSummary)
                .toList();
    }

    // =========================================================
    // BILL / PAYMENT
    // =========================================================

    @Transactional
    public SpecialistAppointmentDetails attachBillToAppointment(
            UUID specialistId,
            UUID appointmentId,
            AttachBillToAppointmentRequest request
    ) {
        Appointment appointment = appointmentRepository
                .findByIdAndSpecialistId(appointmentId, specialistId)
                .orElseThrow(() -> new ApiException(
                        "Appointment not found",
                        HttpStatus.NOT_FOUND
                ));

        appointment.setReceiptUrl(request.billLink());
        appointment.setPaid(true);

        appointmentRepository.save(appointment);

        return toAppointmentDetails(appointment);
    }

    @Transactional
    public SpecialistAppointmentDetails togglePaid(
            UUID specialistId,
            UUID appointmentId
    ) {
        Appointment appointment = appointmentRepository
                .findByIdAndSpecialistId(appointmentId, specialistId)
                .orElseThrow(() -> new ApiException(
                        "Appointment not found",
                        HttpStatus.NOT_FOUND
                ));

        if (appointment.isPaid()) {
            if (appointment.getReceiptUrl() != null) {
                throw new ApiException(
                        "You must delete bill before setting unpaid",
                        HttpStatus.FORBIDDEN
                );
            }
        }

        boolean newPaidStatus = !appointment.isPaid();
        appointment.setPaid(newPaidStatus);

        appointmentRepository.save(appointment);

        return toAppointmentDetails(appointment);
    }

    // =========================================================
    // CLIENT ACTIVITIES
    // =========================================================

    public Page<ClientActivityProjection> getClientAppointmentsAndNotes(
            UUID specialistId,
            UUID clientId,
            int page
    ) {
        Pageable pageable = PageRequest.of(page, 10);

        return appointmentRepository.findClientActivities(
                specialistId,
                clientId,
                pageable
        );
    }

    // =========================================================
    // CANCEL / RESTORE BY SPECIALIST
    // =========================================================

    @Transactional
    public SpecialistAppointmentDetails toggleCancelAppointmentBySpecialist(
            UUID specialistId,
            UUID appointmentId
    ) {
        Appointment appointment = appointmentRepository
                .findByIdAndSpecialistId(appointmentId, specialistId)
                .orElseThrow(() -> new ApiException(
                        "Appointment not found",
                        HttpStatus.NOT_FOUND
                ));

        GoogleCalendarOperation operation;

        switch (appointment.getStatus()) {
            case PLANNED -> {
                appointment.setStatus(AppointmentStatus.CANCELLED);
                operation = GoogleCalendarOperation.DELETE;
            }

            case CANCELLED -> {
                boolean free = availabilityService.availabilityForSpecialist(
                        appointment.getDate(),
                        appointment.getStartTime(),
                        appointment.getEndTime(),
                        specialistId,
                        appointment.getId()
                );

                if (!free) {
                    throw new ApiException(
                            "Time is already taken, cannot restore appointment",
                            HttpStatus.CONFLICT
                    );
                }

                appointment.setStatus(AppointmentStatus.PLANNED);
                operation = GoogleCalendarOperation.UPSERT;
            }

            default -> throw new ApiException(
                    "Appointment with status " + appointment.getStatus()
                            + " cannot be cancelled or restored",
                    HttpStatus.CONFLICT
            );
        }

        appointmentRepository.save(appointment);

        enqueueGoogleCalendarSync(appointment, operation);

        return toAppointmentDetails(appointment);
    }

    // =========================================================
    // RESCHEDULE BY CLIENT
    // =========================================================

    @Transactional
    public ClientAppointmentResponse rescheduleAppointmentByClient(
            UUID clientId,
            RescheduleRequest request
    ) {
        Appointment appointment = appointmentRepository
                .findByIdAndClientId(request.appointmentId(), clientId)
                .orElseThrow(() -> new ApiException(
                        "Appointment not found",
                        HttpStatus.NOT_FOUND
                ));

        org.example.Service.Entity.Service service =
                serviceRepository.findById(appointment.getService().getId())
                        .orElseThrow(() -> new ApiException(
                                "Service not found",
                                HttpStatus.NOT_FOUND
                        ));

        SpecialistSettings settings = specialistSettingRepository
                .findBySpecialist_Id(appointment.getSpecialist().getId())
                .orElseThrow(() -> new ApiException(
                        "Settings not found",
                        HttpStatus.NOT_FOUND
                ));

        long duration = service.getDuration();

        LocalTime endTime = request.startTime().plusMinutes(duration);

        if (!availabilityService.availabilityForClient(
                request.date(),
                request.startTime(),
                endTime,
                appointment.getSpecialist().getId(),
                appointment.getId()
        )) {
            throw new ApiException(
                    "Time is already booked",
                    HttpStatus.CONFLICT
            );
        }

        if (appointment.getStatus() != AppointmentStatus.PLANNED) {
            throw new ApiException(
                    "Only planned appointments can be rescheduled",
                    HttpStatus.CONFLICT
            );
        }

        LocalDateTime start = LocalDateTime.of(
                appointment.getDate(),
                appointment.getStartTime()
        );

        LocalDateTime deadline = start.minusHours(
                settings.getMinBookingNoticeHours()
        );

        if (LocalDateTime.now().isAfter(deadline)) {
            throw new ApiException(
                    "Appointment can be rescheduled no later than "
                            + settings.getMinBookingNoticeHours()
                            + " hours before start",
                    HttpStatus.CONFLICT
            );
        }

        appointment.setDate(request.date());
        appointment.setStartTime(request.startTime());
        appointment.setEndTime(endTime);

        appointmentRepository.save(appointment);

        enqueueGoogleCalendarSync(
                appointment,
                GoogleCalendarOperation.UPSERT
        );

        return toClientAppointmentResponse(appointment);
    }

    // =========================================================
    // UPDATE BY SPECIALIST
    // =========================================================

    @Transactional
    public SpecialistAppointmentDetails updateAppointmentBySpecialist(
            UUID specialistId,
            UUID appointmentId,
            UpdateAppointmentRequest request
    ) {
        Appointment appointment = appointmentRepository
                .findByIdAndSpecialistId(appointmentId, specialistId)
                .orElseThrow(() -> new ApiException(
                        "Appointment not found",
                        HttpStatus.NOT_FOUND
                ));

        boolean noteChanged = request.note() != null
                && !request.note().equals(appointment.getNote());

        if (request.note() != null) {
            appointment.setNote(request.note());
        }

        boolean serviceChanged = request.serviceId() != null
                && !request.serviceId().equals(appointment.getService().getId());

        boolean timeChanged = request.date() != null
                || request.startTime() != null;

        if (!serviceChanged && !timeChanged && !noteChanged) {
            return toAppointmentDetails(appointment);
        }

        if (appointment.getStatus() != AppointmentStatus.PLANNED) {
            throw new ApiException(
                    "Only planned appointments can be rescheduled or changed",
                    HttpStatus.CONFLICT
            );
        }

        org.example.Service.Entity.Service service = appointment.getService();

        if (serviceChanged) {
            service = serviceRepository
                    .findByIdAndSpecialist_Id(request.serviceId(), specialistId)
                    .orElseThrow(() -> new ApiException(
                            "Service not found",
                            HttpStatus.NOT_FOUND
                    ));

            if (!service.isActive()) {
                throw new ApiException(
                        "Service is not active",
                        HttpStatus.CONFLICT
                );
            }
        }

        long duration = service.getDuration();

        if (duration <= 0) {
            throw new ApiException(
                    "Service duration must be positive",
                    HttpStatus.CONFLICT
            );
        }

        LocalDate date = request.date() != null
                ? request.date()
                : appointment.getDate();

        LocalTime start = request.startTime() != null
                ? request.startTime()
                : appointment.getStartTime();

        LocalTime end = start.plusMinutes(duration);

        if (!end.isAfter(start)) {
            throw new ApiException(
                    "Appointment must end on the same day",
                    HttpStatus.BAD_REQUEST
            );
        }

        if (!availabilityService.availabilityForSpecialist(
                date,
                start,
                end,
                specialistId,
                appointment.getId()
        )) {
            throw new ApiException(
                    "Time is already booked",
                    HttpStatus.CONFLICT
            );
        }

        appointment.setService(service);
        appointment.setDuration((int) duration);
        appointment.setDate(date);
        appointment.setStartTime(start);
        appointment.setEndTime(end);
        appointment.setPrice(service.getPrice());

        appointmentRepository.save(appointment);

        enqueueGoogleCalendarSync(
                appointment,
                GoogleCalendarOperation.UPSERT
        );

        return toAppointmentDetails(appointment);
    }

    // =========================================================
    // GET APPOINTMENT DETAILS
    // =========================================================

    @Transactional(readOnly = true)
    public SpecialistAppointmentDetails getAppointmentDetails(
            UUID specialistId,
            UUID appointmentId
    ) {
        Specialist specialist = specialistRepository.findById(specialistId)
                .orElseThrow(() -> new ApiException(
                        "Specialist not found",
                        HttpStatus.NOT_FOUND
                ));

        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ApiException(
                        "Appointment not found",
                        HttpStatus.NOT_FOUND
                ));

        if (!appointment.getSpecialist().getId().equals(specialist.getId())) {
            throw new ApiException(
                    "Appointment not belongs to specialist",
                    HttpStatus.FORBIDDEN
            );
        }

        return toAppointmentDetails(appointment);
    }

    // =========================================================
    // CANCEL BY CLIENT
    // =========================================================

    @Transactional
    public ClientAppointmentResponse cancelAppointmentByClient(
            UUID clientId,
            UUID appointmentId
    ) {
        Appointment appointment = appointmentRepository
                .findByIdAndClientId(appointmentId, clientId)
                .orElseThrow(() -> new ApiException(
                        "Appointment not found",
                        HttpStatus.NOT_FOUND
                ));

        if (appointment.getStatus() != AppointmentStatus.PLANNED) {
            throw new ApiException(
                    "Only planned appointments can be cancelled",
                    HttpStatus.CONFLICT
            );
        }

        SpecialistSettings settings = specialistSettingRepository
                .findBySpecialist_Id(appointment.getSpecialist().getId())
                .orElseThrow(() -> new ApiException(
                        "Settings not found",
                        HttpStatus.NOT_FOUND
                ));

        LocalDateTime start = LocalDateTime.of(
                appointment.getDate(),
                appointment.getStartTime()
        );

        LocalDateTime deadline = start.minusHours(
                settings.getMinBookingNoticeHours()
        );

        if (LocalDateTime.now().isAfter(deadline)) {
            throw new ApiException(
                    "Appointment can be cancelled no later than "
                            + settings.getMinBookingNoticeHours()
                            + " hours before start",
                    HttpStatus.CONFLICT
            );
        }

        appointment.setStatus(AppointmentStatus.CANCELLED);

        appointmentRepository.save(appointment);

        enqueueGoogleCalendarSync(
                appointment,
                GoogleCalendarOperation.DELETE
        );

        return toClientAppointmentResponse(appointment);
    }

    // =========================================================
    // INTERNAL APPOINTMENT CREATION
    // =========================================================

    private Appointment createAppointmentInternal(
            String slug,
            CreateAppointmentRequest request,
            BookingSource source
    ) {
        Specialist specialist = specialistRepository.findBySlug(slug)
                .orElseThrow(() -> new ApiException(
                        "Specialist not found",
                        HttpStatus.NOT_FOUND
                ));

        Client client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ApiException(
                        "Client not found",
                        HttpStatus.NOT_FOUND
                ));

        SpecialistSettings settings = specialistSettingRepository
                .findBySpecialist_Id(specialist.getId())
                .orElseThrow(() -> new ApiException(
                        "Settings not found",
                        HttpStatus.NOT_FOUND
                ));

        org.example.Service.Entity.Service service;

        if (request.serviceId() != null) {
            service = serviceRepository.findById(request.serviceId())
                    .orElseThrow(() -> new ApiException(
                            "Requested service is not found",
                            HttpStatus.NOT_FOUND
                    ));
        } else {
            if (settings.getDefaultService() != null) {
                service = settings.getDefaultService();
            } else {
                throw new ApiException(
                        "Default service is not configured",
                        HttpStatus.CONFLICT
                );
            }
        }

        if (!service.getSpecialist().getId().equals(specialist.getId())) {
            throw new ApiException(
                    "Service does not belong to this specialist",
                    HttpStatus.BAD_REQUEST
            );
        }

        if (!service.isActive()) {
            throw new ApiException(
                    "Service does not active",
                    HttpStatus.CONFLICT
            );
        }

        long duration = service.getDuration();

        if (duration <= 0) {
            throw new ApiException(
                    "Service duration must be positive",
                    HttpStatus.CONFLICT
            );
        }

        LocalTime endTime = request.startTime().plusMinutes(duration);

        Appointment appointment = Appointment.builder()
                .client(client)
                .specialist(specialist)
                .service(service)
                .date(request.date())
                .startTime(request.startTime())
                .endTime(endTime)
                .status(AppointmentStatus.PLANNED)
                .isPaid(false)
                .price(service.getPrice())
                .duration((int) duration)
                .source(source)
                .build();

        boolean available = switch (source) {
            case CLIENT -> {
                long daysBetween = ChronoUnit.DAYS.between(
                        LocalDate.now(),
                        request.date()
                );

                if ((int) daysBetween > settings.getMaxBookingDaysAhead()) {
                    throw new ApiException(
                            "The limit of days for booking has been exceeded",
                            HttpStatus.FORBIDDEN
                    );
                }

                yield availabilityService.availabilityForClient(
                        request.date(),
                        request.startTime(),
                        endTime,
                        specialist.getId(),
                        null
                );
            }

            case SPECIALIST -> availabilityService.availabilityForSpecialist(
                    request.date(),
                    request.startTime(),
                    endTime,
                    specialist.getId(),
                    null
            );
        };

        if (!available) {
            throw new ApiException(
                    "Time is booked",
                    HttpStatus.CONFLICT
            );
        }

        SpecialistClient specialistClient = specialistClientRepository
                .findBySpecialist_IdAndClient_Id(
                        specialist.getId(),
                        client.getId()
                )
                .orElseGet(() -> SpecialistClient.builder()
                        .specialist(specialist)
                        .client(client)
                        .status(ClientStatus.ACTIVE)
                        .build());

        specialistClient.setStatus(ClientStatus.ACTIVE);

        specialistClient = specialistClientRepository.save(specialistClient);

        if (!clientCardRepository.existsBySpecialistClient_Id(specialistClient.getId())) {
            ClientCard card = ClientCard.builder()
                    .specialistClient(specialistClient)
                    .answers(new HashMap<>())
                    .templateVersion(
                            clientCardTemplateRepository
                                    .findBySpecialist_Id(specialist.getId())
                                    .map(ClientCardTemplate::getTemplateVersion)
                                    .orElse(1)
                    )
                    .build();

            clientCardRepository.save(card);
        }

        return appointmentRepository.save(appointment);
    }

    // =========================================================
    // DTO MAPPING
    // =========================================================

    private SpecialistAppointmentDetails toAppointmentDetails(
            Appointment appointment
    ) {
        return new SpecialistAppointmentDetails(
                appointment.getId(),
                appointment.getClient().getId(),
                appointment.getSpecialist().getId(),
                appointment.getService().getId(),
                appointment.getClient().getName(),
                appointment.getService().getServiceName(),
                appointment.getDate(),
                appointment.getStartTime(),
                appointment.getEndTime(),
                appointment.getStatus(),
                appointment.isPaid(),
                appointment.getReceiptUrl(),
                appointment.getPrice(),
                appointment.getDuration(),
                appointment.getNote(),
                appointment.getCreatedAt(),
                appointment.getSource()
        );
    }

    private ClientAppointmentResponse toClientAppointmentResponse(
            Appointment appointment
    ) {
        return new ClientAppointmentResponse(
                appointment.getId(),
                appointment.getDate(),
                appointment.getStartTime(),
                appointment.getEndTime(),
                appointment.getStatus(),
                appointment.getSpecialist().getFullName(),
                appointment.getService().getServiceName(),
                appointment.getPrice(),
                appointment.getDuration(),
                appointment.isPaid()
        );
    }

    private SpecialistAppointmentSummary toSpecialistSummary(
            Appointment appointment
    ) {
        return new SpecialistAppointmentSummary(
                appointment.getId(),
                appointment.getDate(),
                appointment.getStartTime(),
                appointment.getEndTime(),
                appointment.getStatus(),
                appointment.getClient().getId(),
                appointment.getClient().getName(),
                appointment.getService().getServiceName(),
                appointment.getPrice(),
                appointment.isPaid(),
                appointment.getSource()
        );
    }
}
