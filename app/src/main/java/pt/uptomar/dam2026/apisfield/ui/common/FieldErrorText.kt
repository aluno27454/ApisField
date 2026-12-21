package pt.uptomar.dam2026.apisfield.ui.common

import pt.uptomar.dam2026.apisfield.R
import pt.uptomar.dam2026.apisfield.domain.FieldError

/** Mensagem de `strings.xml` para cada motivo de recusa de um campo, partilhada pelos formulários. */
fun FieldError.text(): UiText = UiText.Resource(
    when (this) {
        FieldError.REQUIRED -> R.string.field_required
        FieldError.INVALID_EMAIL -> R.string.field_email_invalid
        FieldError.WEAK_PASSWORD -> R.string.field_password_weak
        FieldError.NAME_LENGTH -> R.string.field_name_length
        FieldError.CONFIRMATION_MISMATCH -> R.string.field_confirmation_mismatch
        FieldError.LABEL_LENGTH -> R.string.field_label_length
        FieldError.INVALID_LATITUDE -> R.string.field_latitude_invalid
        FieldError.INVALID_LONGITUDE -> R.string.field_longitude_invalid
        FieldError.FUTURE_DATE -> R.string.field_future_date
        FieldError.TREATMENT_LENGTH -> R.string.field_treatment_length
        FieldError.NOTES_LENGTH -> R.string.field_notes_length
    }
)
