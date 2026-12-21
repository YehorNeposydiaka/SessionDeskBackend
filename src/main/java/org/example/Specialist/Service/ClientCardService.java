package org.example.Specialist.Service;

import org.example.Appointment.Entity.SpecialistClient;
import org.example.Appointment.Repository.SpecialistClientRepository;
import org.example.Common.Exception.ApiException;
import org.example.Specialist.Entity.ClientCard;
import org.example.Specialist.DTO.ClientCardFieldDefinition;
import org.example.Specialist.DTO.ClientCardFieldOption;
import org.example.Specialist.Entity.ClientCardFieldType;
import org.example.Specialist.DTO.ClientCardSectionDefinition;
import org.example.Specialist.Entity.ClientCardTemplate;
import org.example.Specialist.DTO.ClientCardTemplateDefinition;
import org.example.Specialist.Entity.Specialist;
import org.example.Specialist.Repository.ClientCardRepository;
import org.example.Specialist.Repository.ClientCardTemplateRepository;
import org.example.Specialist.Repository.SpecialistRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class ClientCardService {

    private final ClientCardTemplateRepository templateRepository;
    private final ClientCardRepository clientCardRepository;
    private final SpecialistClientRepository specialistClientRepository;
    private final SpecialistRepository specialistRepository;

    public ClientCardService(
            ClientCardTemplateRepository templateRepository,
            ClientCardRepository clientCardRepository,
            SpecialistClientRepository specialistClientRepository,
            SpecialistRepository specialistRepository
    ) {
        this.templateRepository = templateRepository;
        this.clientCardRepository = clientCardRepository;
        this.specialistClientRepository = specialistClientRepository;
        this.specialistRepository = specialistRepository;
    }

    @Transactional(readOnly = true)
    public Optional<ClientCardTemplate> getTemplate(UUID specialistId) {
        return templateRepository.findBySpecialist_Id(specialistId);
    }

    @Transactional
    public ClientCardTemplate saveTemplate(
            UUID specialistId,
            ClientCardTemplateDefinition definition
    ) {
        validateTemplate(definition);

        ClientCardTemplate template = templateRepository
                .findBySpecialist_Id(specialistId)
                .orElseGet(() -> createTemplate(specialistId, definition));

        if (template.getId() == null) {
            return templateRepository.save(template);
        }

        template.setTemplateDefinition(definition);
        template.setTemplateVersion(template.getTemplateVersion() + 1);

        return templateRepository.save(template);
    }

    @Transactional(readOnly = true)
    public ClientCard getClientCard(UUID specialistId, UUID clientId) {
        SpecialistClient specialistClient = getSpecialistClient(
                specialistId,
                clientId
        );

        Optional<ClientCard> existingCard =
                clientCardRepository.findBySpecialistClient_Id(
                        specialistClient.getId()
                );

        if (existingCard.isPresent()) {
            return existingCard.get();
        }

        int currentTemplateVersion = templateRepository
                .findBySpecialist_Id(specialistId)
                .map(ClientCardTemplate::getTemplateVersion)
                .orElse(1);

        return ClientCard.builder()
                .specialistClient(specialistClient)
                .answers(new HashMap<>())
                .templateVersion(currentTemplateVersion)
                .build();
    }

    @Transactional
    public ClientCard saveClientCard(
            UUID specialistId,
            UUID clientId,
            Map<String, Object> answers
    ) {
        SpecialistClient specialistClient = getSpecialistClient(
                specialistId,
                clientId
        );

        ClientCardTemplate template = templateRepository
                .findBySpecialist_Id(specialistId)
                .orElseThrow(() -> new ApiException(
                        "Client card template not found",
                        HttpStatus.NOT_FOUND
                ));

        Map<String, ClientCardFieldDefinition> fields =
                indexFields(template.getTemplateDefinition());

        Map<String, Object> mergedAnswers = new HashMap<>(
                clientCardRepository
                        .findBySpecialistClient_Id(specialistClient.getId())
                        .map(ClientCard::getAnswers)
                        .orElseGet(HashMap::new)
        );

        if (answers != null) {
            for (Map.Entry<String, Object> answer : answers.entrySet()) {
                String fieldId = answer.getKey();
                Object value = answer.getValue();

                ClientCardFieldDefinition field = fields.get(fieldId);

                if (field == null) {
                    throw new ApiException(
                            "Unknown client card field: " + fieldId,
                            HttpStatus.BAD_REQUEST
                    );
                }

                if (value == null) {
                    mergedAnswers.remove(fieldId);
                    continue;
                }

                validateAnswer(field, value);
                mergedAnswers.put(fieldId, value);
            }
        }

        ClientCard card = clientCardRepository
                .findBySpecialistClient_Id(specialistClient.getId())
                .orElseGet(() -> ClientCard.builder()
                        .specialistClient(specialistClient)
                        .answers(new HashMap<>())
                        .build());

        card.setAnswers(mergedAnswers);
        card.setTemplateVersion(template.getTemplateVersion());

        return clientCardRepository.save(card);
    }

    private ClientCardTemplate createTemplate(
            UUID specialistId,
            ClientCardTemplateDefinition definition
    ) {
        Specialist specialist = specialistRepository.findById(specialistId)
                .orElseThrow(() -> new ApiException(
                        "Specialist not found",
                        HttpStatus.NOT_FOUND
                ));

        return ClientCardTemplate.builder()
                .specialist(specialist)
                .templateDefinition(definition)
                .templateVersion(1)
                .build();
    }

    private SpecialistClient getSpecialistClient(
            UUID specialistId,
            UUID clientId
    ) {
        return specialistClientRepository
                .findBySpecialist_IdAndClient_Id(specialistId, clientId)
                .orElseThrow(() -> new ApiException(
                        "Client not found for this specialist",
                        HttpStatus.NOT_FOUND
                ));
    }

    private void validateTemplate(
            ClientCardTemplateDefinition definition
    ) {
        if (definition == null || definition.sections() == null) {
            throw new ApiException(
                    "Template definition is required",
                    HttpStatus.BAD_REQUEST
            );
        }

        Set<UUID> sectionIds = new HashSet<>();
        Set<UUID> fieldIds = new HashSet<>();

        for (ClientCardSectionDefinition section : definition.sections()) {
            if (section == null
                    || section.id() == null
                    || section.title() == null
                    || section.title().isBlank()) {
                throw new ApiException(
                        "Every section needs an ID and title",
                        HttpStatus.BAD_REQUEST
                );
            }

            if (!sectionIds.add(section.id())) {
                throw new ApiException(
                        "Duplicate section ID: " + section.id(),
                        HttpStatus.BAD_REQUEST
                );
            }

            if (section.fields() == null) {
                continue;
            }

            for (ClientCardFieldDefinition field : section.fields()) {
                if (field == null
                        || field.id() == null
                        || field.label() == null
                        || field.label().isBlank()
                        || field.type() == null) {
                    throw new ApiException(
                            "Every field needs an ID, label, and type",
                            HttpStatus.BAD_REQUEST
                    );
                }

                if (!fieldIds.add(field.id())) {
                    throw new ApiException(
                            "Duplicate field ID: " + field.id(),
                            HttpStatus.BAD_REQUEST
                    );
                }

                validateFieldOptions(field);
            }
        }
    }

    private void validateFieldOptions(ClientCardFieldDefinition field) {
        boolean isChoiceField =
                field.type() == ClientCardFieldType.SELECT
                        || field.type() == ClientCardFieldType.MULTI_SELECT;

        List<ClientCardFieldOption> options = field.options();

        if (isChoiceField && (options == null || options.isEmpty())) {
            throw new ApiException(
                    "Choice field must have options: " + field.label(),
                    HttpStatus.BAD_REQUEST
            );
        }

        if (options == null || options.isEmpty()) {
            return;
        }

        Set<String> optionValues = new HashSet<>();

        for (ClientCardFieldOption option : options) {
            if (option == null
                    || option.value() == null
                    || option.value().isBlank()
                    || option.label() == null
                    || option.label().isBlank()) {
                throw new ApiException(
                        "Field options need a value and label",
                        HttpStatus.BAD_REQUEST
                );
            }

            if (!optionValues.add(option.value())) {
                throw new ApiException(
                        "Duplicate option value in field: " + field.label(),
                        HttpStatus.BAD_REQUEST
                );
            }
        }
    }

    private Map<String, ClientCardFieldDefinition> indexFields(
            ClientCardTemplateDefinition definition
    ) {
        Map<String, ClientCardFieldDefinition> fields = new HashMap<>();

        if (definition == null || definition.sections() == null) {
            return fields;
        }

        for (ClientCardSectionDefinition section : definition.sections()) {
            if (section.fields() == null) {
                continue;
            }

            for (ClientCardFieldDefinition field : section.fields()) {
                fields.put(field.id().toString(), field);
            }
        }

        return fields;
    }

    private void validateAnswer(
            ClientCardFieldDefinition field,
            Object value
    ) {
        boolean valid = switch (field.type()) {
            case TEXT, TEXTAREA -> value instanceof String;

            case NUMBER -> value instanceof Number;

            case DATE -> isValidDate(value);

            case BOOLEAN -> value instanceof Boolean;

            case SELECT -> isValidSelectValue(field, value);

            case MULTI_SELECT -> isValidMultiSelectValue(field, value);
        };

        if (!valid) {
            throw new ApiException(
                    "Invalid answer for field: " + field.label(),
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private boolean isValidDate(Object value) {
        if (!(value instanceof String dateValue)) {
            return false;
        }

        try {
            LocalDate.parse(dateValue);
            return true;
        } catch (DateTimeParseException exception) {
            return false;
        }
    }

    private boolean isValidSelectValue(
            ClientCardFieldDefinition field,
            Object value
    ) {
        if (!(value instanceof String stringValue)) {
            return false;
        }

        return field.options().stream()
                .anyMatch(option -> option.value().equals(stringValue));
    }

    private boolean isValidMultiSelectValue(
            ClientCardFieldDefinition field,
            Object value
    ) {
        if (!(value instanceof List<?> values)) {
            return false;
        }

        Set<String> allowedValues = new HashSet<>();

        for (ClientCardFieldOption option : field.options()) {
            allowedValues.add(option.value());
        }

        for (Object item : values) {
            if (!(item instanceof String stringValue)
                    || !allowedValues.contains(stringValue)) {
                return false;
            }
        }

        return true;
    }
}