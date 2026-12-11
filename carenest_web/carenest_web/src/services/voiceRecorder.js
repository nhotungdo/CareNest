/**
 * Bộ thu âm giọng nói trực tiếp trên trình duyệt xuất chuẩn WAV PCM 16-bit mono 16kHz.
 * Chuẩn WAV 16kHz (~32 KB/giây) phát gốc 100% trên Android / Wear OS MediaPlayer mà không cần chuyển đổi định dạng.
 */

function downsampleBuffer(buffer, inputSampleRate, targetSampleRate) {
  if (targetSampleRate >= inputSampleRate) return buffer;
  const ratio = inputSampleRate / targetSampleRate;
  const newLength = Math.round(buffer.length / ratio);
  const result = new Float32Array(newLength);
  let offsetResult = 0;
  let offsetBuffer = 0;
  while (offsetResult < result.length) {
    const nextOffsetBuffer = Math.round((offsetResult + 1) * ratio);
    let accum = 0;
    let count = 0;
    for (let i = offsetBuffer; i < nextOffsetBuffer && i < buffer.length; i += 1) {
      accum += buffer[i];
      count += 1;
    }
    result[offsetResult] = count > 0 ? accum / count : 0;
    offsetResult += 1;
    offsetBuffer = nextOffsetBuffer;
  }
  return result;
}

function encodeWav(samples, sampleRate) {
  const buffer = new ArrayBuffer(44 + samples.length * 2);
  const view = new DataView(buffer);

  const writeString = (offset, str) => {
    for (let i = 0; i < str.length; i += 1) {
      view.setUint8(offset + i, str.charCodeAt(i));
    }
  };

  writeString(0, 'RIFF');
  view.setUint32(4, 36 + samples.length * 2, true);
  writeString(8, 'WAVE');
  writeString(12, 'fmt ');
  view.setUint32(16, 16, true); // PCM chunk size
  view.setUint16(20, 1, true); // PCM format
  view.setUint16(22, 1, true); // Mono
  view.setUint32(24, sampleRate, true);
  view.setUint32(28, sampleRate * 2, true); // byte rate
  view.setUint16(32, 2, true); // block align
  view.setUint16(34, 16, true); // bits per sample
  writeString(36, 'data');
  view.setUint32(40, samples.length * 2, true);

  let offset = 44;
  for (let i = 0; i < samples.length; i += 1) {
    const clamped = Math.max(-1, Math.min(1, samples[i]));
    view.setInt16(offset, clamped < 0 ? clamped * 0x8000 : clamped * 0x7fff, true);
    offset += 2;
  }

  return new Blob([view], { type: 'audio/wav' });
}

export async function startWavVoiceRecorder({ onLevel } = {}) {
  if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
    throw new Error('Trình duyệt không hỗ trợ ghi âm Micro (yêu cầu HTTPS hoặc localhost).');
  }

  const stream = await navigator.mediaDevices.getUserMedia({
    audio: {
      echoCancellation: true,
      noiseSuppression: true,
      autoGainControl: true,
    },
  });

  const AudioCtx = window.AudioContext || window.webkitAudioContext;
  const audioCtx = new AudioCtx();
  const source = audioCtx.createMediaStreamSource(stream);
  const processor = audioCtx.createScriptProcessor(4096, 1, 1);

  const chunks = [];
  const startedAt = Date.now();

  processor.onaudioprocess = (event) => {
    const channelData = event.inputBuffer.getChannelData(0);
    chunks.push(new Float32Array(channelData));
    if (onLevel) {
      let sum = 0;
      for (let i = 0; i < channelData.length; i += 1) {
        sum += channelData[i] * channelData[i];
      }
      const rms = Math.sqrt(sum / channelData.length);
      onLevel(Math.min(100, Math.round(rms * 280)));
    }
  };

  source.connect(processor);
  processor.connect(audioCtx.destination);

  const stop = async () => {
    try {
      processor.disconnect();
      source.disconnect();
    } catch {
      // ignore disconnect error
    }
    stream.getTracks().forEach((track) => track.stop());
    const inputRate = audioCtx.sampleRate || 44100;
    try {
      await audioCtx.close();
    } catch {
      // ignore close error
    }

    const totalLength = chunks.reduce((acc, c) => acc + c.length, 0);
    const merged = new Float32Array(totalLength);
    let offset = 0;
    for (const chunk of chunks) {
      merged.set(chunk, offset);
      offset += chunk.length;
    }

    const targetRate = 16000;
    const downsampled = downsampleBuffer(merged, inputRate, targetRate);
    const blob = encodeWav(downsampled, targetRate);
    const durationSec = Math.max(1, Math.round((Date.now() - startedAt) / 1000));
    return { blob, durationSec };
  };

  const cancel = async () => {
    try {
      processor.disconnect();
      source.disconnect();
    } catch {
      // ignore
    }
    stream.getTracks().forEach((track) => track.stop());
    try {
      await audioCtx.close();
    } catch {
      // ignore
    }
  };

  return { stop, cancel };
}
