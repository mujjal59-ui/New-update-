package com.example.skills

/**
 * On-demand Scientific Agent Skills catalog & evidence synthesizer
 * inspired by K-Dense-AI/scientific-agent-skills (MIT).
 *
 * Strictly adheres to:
 * - Lazy loading (only loads relevant descriptor; never bundles 170+ skills into APK).
 * - Separates verified evidence vs. hypotheses vs. missing/conflicting evidence.
 * - Flags medical/clinical/high-stakes queries with explicit caution.
 * - Never fabricates citations, DOIs, or study results.
 */
object LxrScientificSkillsEngine {

  data class ScientificSkillDescriptor(
    val id: String,
    val title: String,
    val domain: String,
    val keywords: List<String>,
    val methodologySummary: String,
    val highStakes: Boolean,
  )

  data class EvidenceItem(
    val claim: String,
    val sourceRef: String,
    val verified: Boolean,
    val conflictsWith: String = "",
  )

  data class StructuredResearchReport(
    val query: String,
    val loadedSkills: List<ScientificSkillDescriptor>,
    val verifiedEvidence: List<EvidenceItem>,
    val hypotheses: List<String>,
    val missingOrConflictingEvidence: List<String>,
    val highStakesCaution: String?,
    val formattedReport: String,
  )

  private val SKILL_CATALOG =
    listOf(
      ScientificSkillDescriptor(
        id = "literature_review",
        title = "Systematic Literature Review",
        domain = "Research",
        keywords = listOf("paper", "study", "literature", "arxiv", "pubmed", "citation", "review", "গবেষণা"),
        methodologySummary = "Identify primary peer-reviewed sources, compare sample/method limits, and flag uncited claims.",
        highStakes = false,
      ),
      ScientificSkillDescriptor(
        id = "statistical_analysis",
        title = "Statistical & Data Analysis",
        domain = "Quantitative",
        keywords = listOf("statistics", "p-value", "correlation", "dataset", "regression", "average", "sample", "পরিসংখ্যান"),
        methodologySummary = "Distinguish correlation vs causation, check sample size/variance, and avoid p-hacking claims.",
        highStakes = false,
      ),
      ScientificSkillDescriptor(
        id = "clinical_medical_caution",
        title = "Clinical & Biomedical Research Check",
        domain = "Medical / High-Stakes",
        keywords = listOf("medical", "medicine", "drug", "symptom", "diagnosis", "treatment", "dose", "clinical", "ওষুধ", "রোগ", "চিকিৎসা"),
        methodologySummary = "Evaluate evidence hierarchy (RCT/meta-analysis vs case report) and mandate qualified clinician review.",
        highStakes = true,
      ),
      ScientificSkillDescriptor(
        id = "chemistry_materials",
        title = "Chemistry & Materials Analysis",
        domain = "Physical Sciences",
        keywords = listOf("molecule", "compound", "reaction", "chemistry", "material", "polymer", "catalyst", "রসায়ন"),
        methodologySummary = "Track chemical identifiers, reaction conditions, safety hazards, and experimental uncertainty.",
        highStakes = true,
      ),
      ScientificSkillDescriptor(
        id = "cs_benchmarking",
        title = "Computer Science & Benchmark Evaluation",
        domain = "Engineering",
        keywords = listOf("benchmark", "algorithm", "latency", "throughput", "model", "accuracy", "eval", "অ্যালগরিদম"),
        methodologySummary = "Compare reproducible baselines, hardware specs, dataset splits, and error margins.",
        highStakes = false,
      ),
    )

  /**
   * Loads only the matching skill descriptors on demand (max 2 relevant skills).
   */
  fun selectRelevantSkills(query: String, maxSkills: Int = 2): List<ScientificSkillDescriptor> {
    val clean = query.trim().lowercase()
    if (clean.isBlank()) return emptyList()
    return SKILL_CATALOG
      .mapNotNull { desc ->
        val hits = desc.keywords.count { clean.contains(it) }
        if (hits > 0) desc to hits else null
      }
      .sortedByDescending { it.second }
      .take(maxSkills.coerceIn(1, 3))
      .map { it.first }
  }

  /**
   * Builds a source-based report strictly distinguishing verified evidence, hypotheses,
   * and missing/conflicting evidence. Refuses to fabricate missing citations.
   */
  fun buildResearchReport(
    query: String,
    evidenceItems: List<EvidenceItem>,
    hypotheses: List<String> = emptyList(),
  ): StructuredResearchReport {
    val loaded = selectRelevantSkills(query)
    val sanitizedQuery = LxrSecurityApprovalGuard.redactSecrets(query.trim())

    // Only accept items with non-empty sourceRef as verified evidence.
    val verified = evidenceItems.filter { it.verified && it.sourceRef.isNotBlank() }
    val unverifiedClaims = evidenceItems.filter { !it.verified || it.sourceRef.isBlank() }
    val conflicts = mutableListOf<String>()

    evidenceItems.filter { it.conflictsWith.isNotBlank() }.forEach {
      conflicts.add("Conflict involving '${it.claim}' (${it.sourceRef}) vs '${it.conflictsWith}'.")
    }
    unverifiedClaims.forEach {
      conflicts.add("Missing verified source citation for claim: '${it.claim}'.")
    }
    if (verified.isEmpty()) {
      conflicts.add("No verified primary source attached — do NOT treat conclusions as established fact.")
    }

    val isHighStakes =
      loaded.any { it.highStakes } ||
        SKILL_CATALOG.firstOrNull { it.id == "clinical_medical_caution" }?.keywords?.any { sanitizedQuery.lowercase().contains(it) } == true

    val caution =
      if (isHighStakes) {
        "HIGH-STAKES CAUTION: This topic involves medical, safety, or chemical risk. Informational research only — verify with a qualified licensed professional before acting."
      } else null

    val reportText =
      buildString {
        appendLine("Research Query: $sanitizedQuery")
        appendLine("Loaded Skills (on-demand): ${if (loaded.isEmpty()) "general_evidence_check" else loaded.joinToString { it.id }}")
        if (caution != null) {
          appendLine()
          appendLine("⚠️ $caution")
        }
        appendLine()
        appendLine("Verified Evidence (${verified.size}):")
        if (verified.isEmpty()) appendLine("- None provided (no fabricated citations added).")
        else verified.forEach { appendLine("- ${it.claim} [Source: ${it.sourceRef}]") }
        appendLine()
        appendLine("Hypotheses (${hypotheses.size}):")
        if (hypotheses.isEmpty()) appendLine("- None.")
        else hypotheses.forEach { appendLine("- [HYPOTHESIS] $it") }
        appendLine()
        appendLine("Missing or Conflicting Evidence (${conflicts.size}):")
        conflicts.forEach { appendLine("- $it") }
      }.trim()

    return StructuredResearchReport(
      query = sanitizedQuery,
      loadedSkills = loaded,
      verifiedEvidence = verified,
      hypotheses = hypotheses,
      missingOrConflictingEvidence = conflicts,
      highStakesCaution = caution,
      formattedReport = reportText,
    )
  }
}
