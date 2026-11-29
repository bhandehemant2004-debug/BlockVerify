package com.blockverify.dto;

import com.blockverify.entity.Institute;

/**
 * Safe summary of an authorized institute visible to students when submitting requests.
 */
public record AuthorizedInstituteResponse(
        Long id,
        String name,
        String code
) {
    public static AuthorizedInstituteResponse from(Institute institute) {
        return new AuthorizedInstituteResponse(
                institute.getId(),
                institute.getName(),
                institute.getCode()
        );
    }
}
