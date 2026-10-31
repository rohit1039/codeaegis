package com.codeaegis.backend.service.rag;

import com.codeaegis.backend.dto.CitationDTO;

import java.util.List;

public record RetrievedContext(List<CitationDTO> citations, String contextText) {
}
