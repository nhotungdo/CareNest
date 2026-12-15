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
  return pt && (pt.visibility === undefined || pt.visibility >= minVis);
}

/**
 * Phân tích 33 điểm khớp xương MediaPipe cho 2 trường hợp: Té ngã và Nghi đột quỵ.
 */
export function detectPoseAnomaly(landmarks) {
  if (!landmarks || landmarks.length < 17) {
    return { detected: false, type: null, reason: 'Bình thường' };
  }

  const nose = landmarks[0];
  const lShoulder = landmarks[11];
  const rShoulder = landmarks[12];
  const lHip = landmarks[23];
  const rHip = landmarks[24];

  // 1. Té ngã: Thân người nằm ngang bất thường
  if (isVisible(lShoulder) && isVisible(rShoulder) && isVisible(lHip, 0.45) && isVisible(rHip, 0.45)) {
    const shX = (lShoulder.x + rShoulder.x) / 2;
    const shY = (lShoulder.y + rShoulder.y) / 2;
    const hipX = (lHip.x + rHip.x) / 2;
    const hipY = (lHip.y + rHip.y) / 2;
    const dy = Math.abs(hipY - shY);
    const dx = Math.abs(hipX - shX);
    if (dy < 0.14 || dy < dx * 0.75) {
      return {
        detected: true,
        type: 'FALL',
        reason: 'AI phát hiện dấu hiệu té ngã',
      };
    }
  }

  // 2. Nghi đột quỵ: Đầu / người gục xuống thấp bất thường
  if (isVisible(nose) && isVisible(lShoulder) && isVisible(rShoulder)) {
    const shY = (lShoulder.y + rShoulder.y) / 2;
    if (nose.y > shY + 0.02 || shY > 0.9) {
      return {
        detected: true,
        type: 'STROKE',
        reason: 'AI phát hiện dấu hiệu đột quỵ (gục người bất thường)',
      };
    }
  }

  return { detected: false, type: null, reason: 'Tư thế bình thường' };
}

export function drawPoseSkeleton(canvas, landmarks, isAlert) {
  if (!canvas) return;
  const ctx = canvas.getContext('2d');
  if (!ctx) return;
  ctx.clearRect(0, 0, canvas.width, canvas.height);
  if (!landmarks || landmarks.length === 0) return;

  const color = isAlert ? '#ef4444' : '#10b981';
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

  for (let i = 0; i <= 24; i += 1) {
    const pt = landmarks[i];
    if (isVisible(pt, 0.25)) {
      ctx.beginPath();
      ctx.arc(pt.x * canvas.width, pt.y * canvas.height, 3.5, 0, Math.PI * 2);
      ctx.fill();
    }
  }
}
