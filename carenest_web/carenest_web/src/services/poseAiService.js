import { FilesetResolver, PoseLandmarker } from '@mediapipe/tasks-vision';

let landmarkerPromise = null;

const POSE_CONNECTIONS = [
  [11, 12],
  [11, 13],
  [13, 15],
  [12, 14],
  [14, 16],
  [11, 23],
  [12, 24],
  [23, 24],
  [23, 25],
  [25, 27],
  [24, 26],
  [26, 28],
];

export async function getPoseLandmarker() {
  if (!landmarkerPromise) {
    landmarkerPromise = (async () => {
      const vision = await FilesetResolver.forVisionTasks(
        'https://cdn.jsdelivr.net/npm/@mediapipe/tasks-vision/wasm'
      );
      try {
        return await PoseLandmarker.createFromOptions(vision, {
          baseOptions: {
            modelAssetPath:
              'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task',
            delegate: 'GPU',
          },
          runningMode: 'VIDEO',
          numPoses: 1,
        });
      } catch {
        return await PoseLandmarker.createFromOptions(vision, {
          baseOptions: {
            modelAssetPath:
              'https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task',
            delegate: 'CPU',
          },
          runningMode: 'VIDEO',
          numPoses: 1,
        });
      }
    })();
  }
  return landmarkerPromise;
}

function isVisible(pt, minVis = 0.35) {
  return Boolean(pt && (pt.visibility === undefined || pt.visibility >= minVis));
}

function midpoint(a, b, minVis = 0.35) {
  if (!isVisible(a, minVis) || !isVisible(b, minVis)) return null;
  return {
    x: (a.x + b.x) / 2,
    y: (a.y + b.y) / 2,
  };
}

function bestLowerJoint(a, b, minVis = 0.3) {
  const aOk = isVisible(a, minVis);
  const bOk = isVisible(b, minVis);
  if (aOk && bOk) {
    return { x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 };
  }
  if (aOk) return { x: a.x, y: a.y };
  if (bOk) return { x: b.x, y: b.y };
  return null;
}

/**
 * Đánh giá tư thế tức thời trên 1 frame (đã lọc ngồi xổm và bỏ ngưỡng cứng gây báo giả).
 */
export function evaluateSingleFramePose(landmarks) {
  if (!landmarks || landmarks.length < 25) {
    return {
      hasPerson: false,
      posture: 'UNKNOWN',
      suspicious: false,
      type: null,
      reason: 'Đang tìm người trong khung hình...',
      anchorY: null,
      shY: null,
      noseY: null,
      bodyScale: 0.15,
    };
  }

  const nose = landmarks[0];
  const lShoulder = landmarks[11];
  const rShoulder = landmarks[12];
  const lHip = landmarks[23];
  const rHip = landmarks[24];
  const lKnee = landmarks[25];
  const rKnee = landmarks[26];
  const lAnkle = landmarks[27];
  const rAnkle = landmarks[28];

  const sh = midpoint(lShoulder, rShoulder, 0.35);
  if (!sh) {
    return {
      hasPerson: false,
      posture: 'UNKNOWN',
      suspicious: false,
      type: null,
      reason: 'Đang tìm người trong khung hình...',
      anchorY: null,
      shY: null,
      noseY: null,
      bodyScale: 0.15,
    };
  }

  const hip = midpoint(lHip, rHip, 0.4);
  const knee = bestLowerJoint(lKnee, rKnee, 0.3);
  const ankle = bestLowerJoint(lAnkle, rAnkle, 0.3);

  const shoulderWidth = Math.hypot(
    rShoulder.x - lShoulder.x,
    rShoulder.y - lShoulder.y
  );
  const torsoLen = hip ? Math.hypot(hip.x - sh.x, hip.y - sh.y) : 0;
  const bodyScale = Math.max(shoulderWidth, torsoLen * 0.65, 0.08);
  const anchorY = hip ? (sh.y * 0.65 + hip.y * 0.35) : sh.y;
  const noseOk = isVisible(nose, 0.35);
  const headAboveShoulders = !noseOk || nose.y < sh.y + bodyScale * 0.08;
  const shoulderTiltRatio =
    Math.abs(lShoulder.y - rShoulder.y) / Math.max(shoulderWidth, 0.08);

  // Tính vị trí trung bình của phần đầu đang nhìn thấy (mũi/mắt/tai: index 0..8)
  let headSumY = 0;
  let headCount = 0;
  for (let i = 0; i <= 8; i += 1) {
    if (isVisible(landmarks[i], 0.25)) {
      headSumY += landmarks[i].y;
      headCount += 1;
    }
  }
  const avgHeadY = headCount > 0 ? headSumY / headCount : null;
  const headHeightAboveShoulders = avgHeadY !== null ? sh.y - avgHeadY : null;

  // 1. Loại trừ tư thế NGỒI XỔM (Squat) bình thường:
  // Bắt buộc thấy đủ gối + cổ chân đứng trên sàn, vai cân bằng (không đổ nghiêng), đầu ngẩng, gối nâng ngang/gần hông.
  if (hip && headAboveShoulders && knee && ankle && shoulderTiltRatio < 0.28) {
    const verticalDrop = hip.y - sh.y;
    const dx = Math.abs(hip.x - sh.x);
    const dy = Math.abs(verticalDrop);
    const torsoUpright = verticalDrop > 0 && dy >= dx * 0.65;

    const feetUnderKnees =
      ankle.y > knee.y + bodyScale * 0.24 &&
      ankle.y > hip.y + bodyScale * 0.2 &&
      knee.y <= hip.y + bodyScale * 0.32;

    if (torsoUpright && feetUnderKnees) {
      return {
        hasPerson: true,
        posture: 'SQUAT',
        suspicious: false,
        type: null,
        reason: 'Tư thế ngồi xổm bình thường',
        anchorY,
        shY: sh.y,
        noseY: noseOk ? nose.y : null,
        bodyScale,
      };
    }
  }

  // 2. Tư thế nghi TÉ NGÃ / GỤC NGÃ XUỐNG SÀN:
  // - Thân nằm ngang (ngã sang trái/phải)
  // - Hoặc đổ nghiêng vai rõ rệt ở nửa dưới khung hình (ngã chéo / ngã ngửa về phía camera góc cao)
  // - Hoặc thân bị nén phối cảnh khi nằm ngửa trên sàn ở vùng thấp khung hình
  if (hip) {
    const dy = Math.abs(hip.y - sh.y);
    const dx = Math.abs(hip.x - sh.x);
    const torsoHorizontal = dy < dx * 0.65;
    const legsNotVertical =
      !knee ||
      !ankle ||
      ankle.y - hip.y < bodyScale * 0.5;
    const torsoCompressedLow =
      dy < bodyScale * 0.45 &&
      (dx >= bodyScale * 0.35 || (sh.y > 0.5 && legsNotVertical));
    const tiltedCollapseLow =
      shoulderTiltRatio >= 0.32 && (anchorY >= 0.48 || sh.y >= 0.46);
    const foreshortenedFloorLie =
      anchorY >= 0.58 &&
      sh.y >= 0.52 &&
      dy < bodyScale * 0.72 &&
      legsNotVertical;

    if (
      torsoHorizontal ||
      torsoCompressedLow ||
      tiltedCollapseLow ||
      foreshortenedFloorLie
    ) {
      return {
        hasPerson: true,
        posture: 'HORIZONTAL',
        suspicious: true,
        type: 'FALL',
        reason: 'Nghi dấu hiệu té ngã / gục ngã xuống sàn',
        anchorY,
        shY: sh.y,
        noseY: noseOk ? nose.y : null,
        bodyScale,
      };
    }
  }

  // 3. Tư thế gục đầu sâu nghi ĐỘT QUỴ (đã bỏ `shY > 0.9` gây báo giả khi ngồi thấp):
  // - Mũi tụt xuống dưới đường vai (`nose.y > sh.y + 0.08 * bodyScale`)
  // - Hoặc úp mặt gục đầu sát trước webcam: vùng mặt (mũi/miệng) bị che khuất xuống dưới và cụm đầu sụp sát ngang vai (`headHeightAboveShoulders < 0.26 * bodyScale`)
  const faceHiddenDown =
    !isVisible(nose, 0.55) &&
    !isVisible(landmarks[9], 0.45) &&
    !isVisible(landmarks[10], 0.45);
  const deepHeadCollapsed =
    headHeightAboveShoulders !== null &&
    headHeightAboveShoulders < bodyScale * 0.25;
  const moderateFaceHiddenCollapsed =
    faceHiddenDown &&
    headHeightAboveShoulders !== null &&
    headHeightAboveShoulders < bodyScale * 0.3;
  const deepNoseDrop = noseOk && nose.y >= sh.y - bodyScale * 0.02;

  if (deepNoseDrop || deepHeadCollapsed || moderateFaceHiddenCollapsed) {
    return {
      hasPerson: true,
      posture: 'SLUMP',
      suspicious: true,
      type: 'STROKE',
      reason: 'Nghi dấu hiệu đột quỵ (gục đầu sâu bất thường)',
      anchorY,
      shY: sh.y,
      noseY: noseOk ? nose.y : avgHeadY,
      headHeightAboveShoulders,
      bodyScale,
    };
  }

  return {
    hasPerson: true,
    posture: 'NORMAL',
    suspicious: false,
    type: null,
    reason: 'Tư thế bình thường',
    anchorY,
    shY: sh.y,
    noseY: noseOk ? nose.y : avgHeadY,
    headHeightAboveShoulders,
    bodyScale,
  };
}

/**
 * Bộ theo dõi theo thời gian: kết hợp Vận tốc rơi + Thời gian xác nhận + Độ bất động
 * để phân biệt ngã thật (bổ xuống nhanh rồi nằm ngang) với cúi nhặt đồ / ngồi xổm / nằm nghỉ.
 */
export function createPoseFallTracker(options = {}) {
  const historyWindowMs = options.historyWindowMs ?? 1500;
  const rapidDropValidMs = options.rapidDropValidMs ?? 4000;
  const rapidFallConfirmMs = options.rapidFallConfirmMs ?? 1500;
  const rapidSlumpConfirmMs = options.rapidSlumpConfirmMs ?? 2000;
  const slowAnomalyConfirmMs = options.slowAnomalyConfirmMs ?? 5000;
  const minDropFrameVel = options.minDropFrameVel ?? 0.28;
  const minDropScaleVel = options.minDropScaleVel ?? 1.15;
  const minHeadDropScaleVel = options.minHeadDropScaleVel ?? 0.9;
  const minDropSpan = options.minDropSpan ?? 0.08;

  let history = [];
  let lastRapidDropAt = null;
  let lastRapidHeadDropAt = null;
  let rapidDropPeakVel = 0;
  let preDropAnchorY = null;
  let anomalyStartAt = null;
  let anomalyType = null;

  function resetAnomaly() {
    anomalyStartAt = null;
    anomalyType = null;
  }

  function resetAll() {
    history = [];
    lastRapidDropAt = null;
    lastRapidHeadDropAt = null;
    rapidDropPeakVel = 0;
    preDropAnchorY = null;
    resetAnomaly();
  }

  function update(landmarks, nowMs = Date.now()) {
    const frame = evaluateSingleFramePose(landmarks);

    if (!frame.hasPerson || frame.anchorY === null) {
      resetAnomaly();
      return {
        ...frame,
        detected: false,
        pending: false,
        triggerMode: null,
        dropVelocity: 0,
        hadRapidDrop: false,
      };
    }

    history.push({
      t: nowMs,
      anchorY: frame.anchorY,
      shY: frame.shY,
      noseY: frame.noseY,
      headGap: frame.headHeightAboveShoulders ?? null,
      bodyScale: frame.bodyScale,
    });
    history = history.filter((item) => nowMs - item.t <= historyWindowMs);

    // Tính vận tốc hạ trọng tâm xuống (dương khi đi từ trên xuống dưới khung hình)
    // Và tốc độ gục đầu xuống vai (phát hiện đang ngồi dùng ĐT đột nhiên gục người xuống)
    let maxFrameVel = 0;
    let maxScaleVel = 0;
    let maxHeadDropScaleVel = 0;
    for (const prev of history) {
      const dtSec = (nowMs - prev.t) / 1000;
      if (dtSec < 0.18 || dtSec > 1.2) continue;
      const deltaY = frame.anchorY - prev.anchorY;
      if (deltaY >= minDropSpan) {
        const frameVel = deltaY / dtSec;
        const scaleVel = frameVel / Math.max(frame.bodyScale, 0.08);
        if (frameVel > maxFrameVel) maxFrameVel = frameVel;
        if (scaleVel > maxScaleVel) maxScaleVel = scaleVel;
      }
      if (
        prev.headGap !== null &&
        frame.headHeightAboveShoulders !== null &&
        frame.headHeightAboveShoulders !== undefined
      ) {
        const headDrop = prev.headGap - frame.headHeightAboveShoulders;
        if (headDrop >= frame.bodyScale * 0.15) {
          const headScaleVel = headDrop / (dtSec * Math.max(frame.bodyScale, 0.08));
          if (headScaleVel > maxHeadDropScaleVel) maxHeadDropScaleVel = headScaleVel;
        }
      }
    }

    const isRapidDropNow =
      maxFrameVel >= minDropFrameVel || maxScaleVel >= minDropScaleVel;
    if (isRapidDropNow) {
      if (
        (lastRapidDropAt === null || nowMs - lastRapidDropAt > rapidDropValidMs) &&
        history.length > 0
      ) {
        preDropAnchorY = history[0].anchorY;
      }
      lastRapidDropAt = nowMs;
      if (maxFrameVel > rapidDropPeakVel) {
        rapidDropPeakVel = maxFrameVel;
      }
    }
    if (maxHeadDropScaleVel >= minHeadDropScaleVel) {
      lastRapidHeadDropAt = nowMs;
    }

    // Nếu người tự đứng/ngồi dậy lại về gần vị trí cũ thì xóa trạng thái rơi nhanh
    const hasRecoveredHeight =
      preDropAnchorY !== null &&
      frame.anchorY < preDropAnchorY + 0.05 &&
      !frame.suspicious;
    if (hasRecoveredHeight) {
      lastRapidDropAt = null;
      lastRapidHeadDropAt = null;
      rapidDropPeakVel = 0;
      preDropAnchorY = null;
    }

    const hadRapidDrop =
      lastRapidDropAt !== null && nowMs - lastRapidDropAt <= rapidDropValidMs;
    const hadRapidHeadDrop =
      lastRapidHeadDropAt !== null &&
      nowMs - lastRapidHeadDropAt <= rapidDropValidMs;

    // Tính mức độ cử động gần đây trong ~1 giây cuối (phân biệt nằm im vs đang loay hoay nhặt đồ)
    const motionWindow = history.filter((item) => nowMs - item.t <= 900);
    let maxMotionDelta = 0;
    if (motionWindow.length >= 2) {
      const oldest = motionWindow[0];
      maxMotionDelta = Math.abs(frame.shY - oldest.shY);
    }
    const isRelativelyStill = maxMotionDelta <= frame.bodyScale * 0.25;

    if (!frame.suspicious) {
      resetAnomaly();
      return {
        ...frame,
        detected: false,
        pending: false,
        triggerMode: null,
        dropVelocity: Number(maxFrameVel.toFixed(2)),
        hadRapidDrop,
      };
    }

    // Đang ở tư thế nghi ngờ (HORIZONTAL hoặc SLUMP)
    if (anomalyStartAt === null || anomalyType !== frame.type) {
      anomalyStartAt = nowMs;
      anomalyType = frame.type;
    }
    const heldMs = nowMs - anomalyStartAt;

    // Nhánh A: Vừa bổ/rơi xuống nhanh + chuyển sang nằm ngang -> chốt nhanh sau ~1.5s
    if (hadRapidDrop && frame.type === 'FALL') {
      if (heldMs >= rapidFallConfirmMs) {
        return {
          ...frame,
          detected: true,
          pending: false,
          triggerMode: 'RAPID_FALL',
          dropVelocity: Number(rapidDropPeakVel.toFixed(2)),
          hadRapidDrop: true,
          reason: `AI phát hiện té ngã / gục ngã đột ngột (tụt nhanh ${rapidDropPeakVel.toFixed(2)}/s & nằm ngang)`,
        };
      }
      return {
        ...frame,
        detected: false,
        pending: true,
        triggerMode: null,
        dropVelocity: Number(rapidDropPeakVel.toFixed(2)),
        hadRapidDrop: true,
        reason: 'Phát hiện bổ người nhanh, đang xác minh có tự đứng dậy...',
      };
    }

    // Nhánh A2: Đang ngồi/đứng đột nhiên gục đầu sâu xuống thấp (`SLUMP` + tụt đầu/người nhanh) -> chốt sau 2s
    if ((hadRapidDrop || hadRapidHeadDrop) && frame.type === 'STROKE') {
      if (heldMs >= rapidSlumpConfirmMs) {
        return {
          ...frame,
          detected: true,
          pending: false,
          triggerMode: 'RAPID_SLUMP',
          dropVelocity: Number(maxFrameVel.toFixed(2)),
          hadRapidDrop: true,
          reason: 'AI phát hiện đột ngột gục người bất thường (nghi đột quỵ)',
        };
      }
      return {
        ...frame,
        detected: false,
        pending: true,
        triggerMode: null,
        dropVelocity: Number(maxFrameVel.toFixed(2)),
        hadRapidDrop: true,
        reason: 'Phát hiện gục đầu đột ngột, đang xác minh...',
      };
    }

    // Nhánh B: Không thấy cú rơi nhanh (ngã chậm / khuất góc / gục đầu từ từ) -> chờ bất động lâu hơn (5s)
    if (!isRelativelyStill) {
      // Nếu người vẫn đang cử động rõ (đang xoay người, nhặt đồ...) thì lùi mốc bất động lại
      anomalyStartAt = nowMs;
      return {
        ...frame,
        detected: false,
        pending: true,
        triggerMode: null,
        dropVelocity: Number(maxFrameVel.toFixed(2)),
        hadRapidDrop,
        reason: 'Người vẫn đang cử động, tiếp tục theo dõi...',
      };
    }

    if (heldMs >= slowAnomalyConfirmMs) {
      return {
        ...frame,
        detected: true,
        pending: false,
        triggerMode: 'PROLONGED_IMMOBILITY',
        dropVelocity: Number(maxFrameVel.toFixed(2)),
        hadRapidDrop,
        reason:
          frame.type === 'FALL'
            ? 'AI phát hiện nằm bất động trên sàn (nghi té ngã / đột quỵ)'
            : 'AI phát hiện dấu hiệu đột quỵ (gục đầu bất động kéo dài)',
      };
    }

    const remainSec = Math.max(
      1,
      Math.ceil((slowAnomalyConfirmMs - heldMs) / 1000)
    );
    return {
      ...frame,
      detected: false,
      pending: true,
      triggerMode: null,
      dropVelocity: Number(maxFrameVel.toFixed(2)),
      hadRapidDrop,
      reason: `Đang xác minh tư thế bất thường (${remainSec}s)...`,
    };
  }

  return {
    update,
    reset: resetAll,
  };
}

/**
 * Giữ hàm tương thích cho caller đơn lẻ (đã áp dụng lọc ngồi xổm & bỏ ngưỡng shY > 0.9).
 */
export function detectPoseAnomaly(landmarks) {
  const res = evaluateSingleFramePose(landmarks);
  return {
    detected: res.suspicious,
    type: res.type,
    reason: res.reason,
    posture: res.posture,
  };
}

export function drawPoseSkeleton(canvas, landmarks, isAlert, isPending = false) {
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  ctx.clearRect(0, 0, canvas.width, canvas.height);
  if (!landmarks || landmarks.length === 0) return;

  const color = isAlert ? '#ef4444' : isPending ? '#f59e0b' : '#10b981';
  ctx.strokeStyle = color;
  ctx.fillStyle = color;
  ctx.lineWidth = 2.5;

  for (const [a, b] of POSE_CONNECTIONS) {
    const pa = landmarks[a];
    const pb = landmarks[b];
    if (isVisible(pa, 0.25) && isVisible(pb, 0.25)) {
      ctx.beginPath();
      ctx.moveTo(pa.x * canvas.width, pa.y * canvas.height);
      ctx.lineTo(pb.x * canvas.width, pb.y * canvas.height);
      ctx.stroke();
    }
  }

  for (let i = 0; i <= 28; i += 1) {
    const pt = landmarks[i];
    if (isVisible(pt, 0.25)) {
      ctx.beginPath();
      ctx.arc(pt.x * canvas.width, pt.y * canvas.height, 3.5, 0, Math.PI * 2);
      ctx.fill();
    }
  }
}
