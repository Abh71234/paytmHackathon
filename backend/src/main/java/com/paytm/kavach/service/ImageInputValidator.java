package com.paytm.kavach.service;

import java.util.Locale;
import java.util.Set;

/** Accepts only image types Gemini can read, so arbitrary files are never forwarded. */
final class ImageInputValidator {

    private static final Set<String> ALLOWED_MIME_TYPES =
            Set.of("image/png", "image/jpeg", "image/webp", "image/heic", "image/heif");

    private ImageInputValidator() {}

    static boolean hasImage(String imageBase64) {
        return imageBase64 != null && !imageBase64.isBlank();
    }

    /** Returns the normalised MIME type, or throws if the image is not an accepted type. */
    static String validate(String imageBase64, String imageMimeType) {
        String mime = imageMimeType;
        if ((mime == null || mime.isBlank()) && imageBase64.startsWith("data:")) {
            int end = imageBase64.indexOf(';');
            mime = end > 5 ? imageBase64.substring(5, end) : null;
        }
        mime = mime == null || mime.isBlank() ? "image/png" : mime.trim().toLowerCase(Locale.ROOT);
        if (mime.equals("image/jpg")) {
            mime = "image/jpeg";
        }
        if (!ALLOWED_MIME_TYPES.contains(mime)) {
            throw new IllegalArgumentException(
                    "Unsupported image type '" + mime + "'. Upload a PNG, JPEG, WEBP or HEIC screenshot.");
        }
        return mime;
    }
}
