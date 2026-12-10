package com.nullnumber1.aifit.core.speech

import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import java.io.File

/** Runs one offline recognition over the samples of a finished recording. */
internal interface Recognizer {
  fun recognize(samples: FloatArray): String

  fun close()
}

/** GigaAM-v4 transducer from an installed model directory (D25). */
internal class SherpaRecognizer(modelDir: File) : Recognizer {
  private val recognizer =
    OfflineRecognizer(
      config =
        OfflineRecognizerConfig(
          featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = FEATURE_DIM),
          modelConfig =
            OfflineModelConfig(
              transducer =
                OfflineTransducerModelConfig(
                  encoder = File(modelDir, ENCODER).path,
                  decoder = File(modelDir, DECODER).path,
                  joiner = File(modelDir, JOINER).path,
                ),
              tokens = File(modelDir, TOKENS).path,
              numThreads = NUM_THREADS,
              modelType = MODEL_TYPE,
            ),
        ),
    )

  override fun recognize(samples: FloatArray): String {
    val stream = recognizer.createStream()
    return try {
      stream.acceptWaveform(samples, SAMPLE_RATE)
      recognizer.decode(stream)
      recognizer.getResult(stream).text
    } finally {
      stream.release()
    }
  }

  override fun close() = recognizer.release()

  private companion object {
    const val SAMPLE_RATE = 16_000
    const val FEATURE_DIM = 80
    const val NUM_THREADS = 4
    const val MODEL_TYPE = "nemo_transducer"
    const val ENCODER = "encoder.int8.onnx"
    const val DECODER = "decoder.onnx"
    const val JOINER = "joiner.onnx"
    const val TOKENS = "tokens.txt"
  }
}
