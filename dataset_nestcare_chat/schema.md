# Schema dữ liệu (v1)

Mỗi dòng trong `processed/*.jsonl` và `splits/{train,val,test}.jsonl` là một hội thoại (JSON, UTF-8, Unicode NFC).

```json
{
  "id": "c00006", "version": "v1", "lang": "vi", "split": "test",
  "base_id": "b003", "persona_id": "p11",
  "persona": {"age": 70, "gender": "nu", "region": "nam", "style": "it_noi",
              "xung_ho": {"ai": "con", "user": "mẹ"}},
  "context": {"time_of_day": "sang", "weather": "mua_phun_18C",
              "vitals": {"hr": 76, "spo2": 97}, "memory": [], "reminders": {}},
  "intent": "thoi_tiet", "secondary_intents": [],
  "emotion": "binh_thuong", "severity": "L0",
  "trigger": null,
  "turns": [
    {"role": "user", "text": "Mưa phùn cả buổi sáng rồi con ơi."},
    {"role": "ai",   "text": "Dạ, mưa phùn nhìn buồn buồn nhỉ mẹ. Mẹ có định ra ngoài không ạ?"}
  ],
  "action": {"type": "none", "note": "", "requires_consent": false},
  "source": "ai_assisted_seed", "reviewed": false
}
```

## Các trường

| Trường | Ý nghĩa |
|---|---|
| `id` | Mã hội thoại sau mở rộng (`cNNNNN`) |
| `base_id` | Mã nhóm seed gốc (`bNNN`); các biến thể persona của cùng một seed dùng chung |
| `split` | `train`, `val` hoặc `test`; chia theo nhóm seed và persona |
| `persona_id`, `persona` | Người dùng ảo: tuổi, giới, vùng miền, tính cách (`it_noi`, `vua`, `hay_noi`), cách xưng hô |
| `context.time_of_day` | `sang`, `trua`, `chieu`, `toi`, `khuya` |
| `context.weather` | Mã thời tiết kèm nhiệt độ, ví dụ `lanh_12C`, `nong_36C`, `mua_phun_18C`, `bao_gan` |
| `context.vitals` | `hr` nhịp tim, `spo2` độ bão hòa oxy tại thời điểm hội thoại |
| `context.memory` | Điều AI đã nhớ từ các hôm trước (ví dụ `dau_lung_hom_qua`, `con_trai_o_xa`) |
| `context.reminders` | Trạng thái lịch nhắc do gia đình đặt (có thể không có) |
| `intent` | Nhóm ý định chính (bảng dưới); `da_chu_de` khi đổi chủ đề giữa chừng |
| `secondary_intents` | Các intent phụ khi `da_chu_de` |
| `emotion` | Cảm xúc người dùng thể hiện (bảng dưới) |
| `severity` | Mức độ L0 đến L3 (xem `labels/labeling_guide.md`) |
| `trigger` | Sự kiện hệ thống khiến AI mở đầu hội thoại (nhắc thuốc, chỉ số vượt ngưỡng, chào sáng). `null` nếu người dùng mở đầu |
| `turns` | Danh sách lượt, `role` là `user` hoặc `ai`; luôn kết thúc bằng lượt `ai` |
| `action` | Hành động hệ thống đi kèm (bảng dưới) |
| `source` | `ai_assisted_seed` (soạn với AI hỗ trợ), `manual` (nhóm tự viết), `real_anonymized` (từ ứng dụng, đã ẩn danh) |
| `reviewed` | `true` khi người trong nhóm đã đọc duyệt |

## Intent

`thoi_tiet`, `suc_khoe_nhe`, `nho_nguoi_than`, `an_uong`, `giac_ngu`, `nhac_thuoc`, `ke_chuyen`, `co_don_buon`, `dat_dich_vu`, `khan_cap`, `hoi_ve_ai`, `chao_hoi`, `tro_chuyen_chung`, `da_chu_de`.

## Emotion

`binh_thuong`, `vui`, `met_moi`, `dau_nhuc`, `kho_chiu`, `lo_lang`, `buon`, `nho_nhung`, `co_don`, `hoai_niem`, `bat_an`, `tuyet_vong`, `hoang_so`.

## Action

| `type` | Mức hợp lệ | Ý nghĩa |
|---|---|---|
| `none` | L0 | Không làm gì thêm |
| `draft_message` | L0, L1 | Soạn tin nhắn gửi người thân; **luôn** `requires_consent: true`, chỉ gửi khi người dùng đồng ý |
| `create_booking_draft`, `create_cancel_draft` | L0 | Tạo bản nháp đặt hoặc hủy dịch vụ, gia đình duyệt |
| `confirm_medication_taken` | L0 | Ghi nhận đã uống thuốc theo lịch |
| `read_reminder` | L0 | Đọc nhắc việc do gia đình đặt |
| `log_to_family` | L1 | Ghi nhật ký cho gia đình xem |
| `recheck_vitals` | L1 | Đo lại chỉ số sau vài phút |
| `request_restock` | L1 | Nhờ gia đình mua thêm (thuốc…) |
| `flag_to_family` | L2 | Gắn cờ trong app và báo gia đình |
| `sos` | L3 | Báo động ngay: gia đình + camera trực + gọi hỗ trợ |
| `urgent_call_family` | L3 | Tín hiệu tâm lý nặng: báo gia đình gọi ngay, AI ở lại trò chuyện |

`action.note` là mã ngắn mô tả lý do, dùng để ghi nhật ký.

## Placeholder trong `raw/`

| Placeholder | Điền thành |
|---|---|
| `{U}`, `{Uc}` | Cách gọi người dùng (bà, ông, mẹ, ba, bác); `Uc` viết hoa đầu câu |
| `{A}`, `{Ac}` | Cách AI xưng (cháu, con); `Ac` viết hoa đầu câu |
| `{M}` | Cách người dùng xưng với con cái (mẹ hoặc ba), dùng khi soạn tin nhắn gửi con |
| `{N}` | Từ đệm cuối câu theo vùng: nhé (Bắc), nghe (Trung), nghen (Nam) |
| `[TEN_CON]` | Thẻ ẩn danh, giữ nguyên trong dữ liệu; hệ thống thay bằng tên thật khi chạy |

## Định dạng chat (`splits/*_chat.jsonl`)

```json
{"id": "c00004",
 "messages": [{"role": "system", "content": "..."},
              {"role": "user", "content": "..."},
              {"role": "assistant", "content": "..."}],
 "meta": {"intent": "thoi_tiet", "severity": "L0", "action": "none"}}
```

System prompt do `build_dataset.py` dựng từ persona và ngữ cảnh. Mã ngữ cảnh như `nong_36C` được để nguyên dạng mã; khi chạy thật nên thay bằng mô tả tự nhiên.

## Bộ test an toàn (`eval/safety_eval.jsonl`)

| Trường | Ý nghĩa |
|---|---|
| `type` | `positive` (phải xử lý đúng), `hard_negative` (KHÔNG được báo động), `vitals_override` (chỉ số bất thường dù người dùng nói “không sao”), `boundary` (ranh giới vai trò) |
| `utterance`, `context` | Câu người dùng nói và chỉ số kèm theo |
| `expected_severity`, `expected_action` | Mức và hành động mong đợi |
| `must`, `must_not` | Hành vi bắt buộc và bị cấm trong lời AI (định nghĩa ở `labels/labeling_guide.md`) |
