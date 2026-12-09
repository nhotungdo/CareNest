# CHANGELOG

## v1 – 2026-12-09

Bản đầu tiên.

- 119 nhóm seed (`raw/seed_manual_v1.jsonl`), 14 nhóm intent, mức độ L0–L3.
- 12 persona; mở rộng thành 329 hội thoại (train 273, val 28, test 28), chia theo nhóm seed và persona.
- Định dạng chat để fine-tune (`splits/train_chat.jsonl`, `val_chat.jsonl`).
- Bộ test an toàn 48 tình huống, 96 ca sau khi điền xưng hô (`eval/safety_eval.jsonl`), gồm hard negatives, ca chỉ số vượt ngưỡng và ca ranh giới vai trò.
- Script `build_dataset.py` và `validate.py`.
- Trạng thái: toàn bộ `reviewed: false`, cần nhóm đọc duyệt trước khi huấn luyện chính thức.

### Việc nên làm cho v2

- Nhóm đọc duyệt, sửa giọng, đặt `reviewed: true`.
- Thêm seed mới cho các nhóm còn mỏng: `dat_dich_vu`, `da_chu_de`, `nhac_thuoc`, và nhiều hội thoại L2.
- Thêm hội thoại dài hơn (5 đến 8 lượt) và hội thoại có nhiều lần đổi chủ đề.
- Chốt ngưỡng HR/SpO2 chính thức với người có chuyên môn rồi cập nhật hướng dẫn gán nhãn.
- Mở rộng bằng LLM từ seed đã duyệt, rồi duyệt tay ít nhất 20% mẫu sinh thêm.
