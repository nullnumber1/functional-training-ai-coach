package com.nullnumber1.aifit.core.speech

/**
 * A single uncompressed model file served by the release; [bytes] and [sha256] verify the download.
 */
data class SpeechModelFile(val name: String, val bytes: Long, val sha256: String)

/**
 * A speech-recognition model the app downloads on first use (F11). Each [files] entry is fetched
 * separately from [baseUrl] into app storage; the model is installed once all of them are verified.
 */
data class SpeechModel(
  val id: String,
  val baseUrl: String,
  val files: List<SpeechModelFile>,
) {
  val totalBytes: Long = files.sumOf { it.bytes }

  companion object {
    /** GigaAM-v4 ru-en with punctuation, chosen by research R3 (docs/requirements.md). */
    val GigaAmV4: SpeechModel =
      SpeechModel(
        id = "giga-am-v4-ru-en-punct",
        baseUrl =
          "https://github.com/nullnumber1/gigaam-v4-sherpa-onnx/releases/download/" +
            "giga-am-v4-ru-en-2026-11-28/",
        files =
          listOf(
            SpeechModelFile(
              "tokens.txt",
              9982L,
              "4af4f59269ff664ea6a55838b12fa0cb5e07bd5e019202b4d38b3fbc9275e923",
            ),
            SpeechModelFile(
              "joiner.onnx",
              2712927L,
              "5dd00da87105cefba92ee239a04d6e1fdb8b22c3e8240223aa435da732828aee",
            ),
            SpeechModelFile(
              "decoder.onnx",
              4600143L,
              "af4b2b18119edd8886f7f1707e425fdf6d33b04fecee10694946c097b75073d2",
            ),
            SpeechModelFile(
              "encoder.int8.onnx",
              240077125L,
              "fb46dc31e87e4984dae9a2505dceb2cb9bf7b45dc12992dd09425dc0a773ce9d",
            ),
          ),
      )
  }
}
