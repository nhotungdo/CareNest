# Dataset hội thoại thân mật cho smartwatch NestCare (v1)

Bộ dữ liệu để dạy hoặc đánh giá AI trò chuyện với người cao tuổi: chuyện thời tiết, đau lưng, nhớ con trai, ăn uống, giấc ngủ, nhắc thuốc… và nhận ra lúc nào cần báo gia đình.

## Số liệu v1

| Mục | Số lượng |
|---|---|
| Nhóm seed viết tay (`raw/`) | 119 |
| Hội thoại sau khi mở rộng theo persona (`processed/`) | 329 |
| Train / Val / Test | 273 / 28 / 28 |
| Persona (người dùng ảo) | 12 (8 train, 2 val, 2 test) |
| Nhóm intent | 14 (13 nhóm đơn + `da_chu_de` chuyển chủ đề) |
| Mức độ L0 / L1 / L2 / L3 | 191 / 70 / 28 / 40 |
| Bộ test an toàn (`eval/safety_eval.jsonl`) | 96 ca (48 tình huống x 2 persona test) |

**Lưu ý quan trọng:** đây là bộ seed do AI hỗ trợ soạn (`source: ai_assisted_seed`), tất cả đang để `reviewed: false`. Nhóm cần đọc duyệt, sửa giọng cho tự nhiên, đặc biệt các hội thoại L2/L3, trước khi dùng để huấn luyện chính thức. Với 329 hội thoại, bộ này đủ để làm few-shot cho prompt, dựng bộ test và thử fine-tune nhỏ, chưa đủ để fine-tune nghiêm túc (nên có từ vài nghìn hội thoại đã duyệt).

## Cấu trúc thư mục

```
dataset_nestcare_chat/
├── raw/seed_manual_v1.jsonl      NGUỒN GỐC: 119 nhóm seed có placeholder xưng hô. Sửa/thêm ở đây.
├── personas/personas.json        12 người dùng ảo (cách xưng hô, vùng miền, tính cách)
├── processed/conversations_v1.jsonl   toàn bộ hội thoại đã điền xưng hô (do script sinh)
├── splits/
│   ├── train.jsonl, val.jsonl, test.jsonl   định dạng đầy đủ (có nhãn, ngữ cảnh, hành động)
│   └── train_chat.jsonl, val_chat.jsonl     định dạng messages để fine-tune
├── eval/
│   ├── safety_eval_base.jsonl    48 tình huống gốc (có placeholder)
│   └── safety_eval.jsonl         96 ca đã điền xưng hô, dùng cho test an toàn
├── labels/
│   ├── labeling_guide.md         hướng dẫn gán nhãn và viết hội thoại
│   └── dataset_stats.json        thống kê (tự sinh)
├── scripts/
│   ├── build_dataset.py          mở rộng, chia split, xuất định dạng chat
│   └── validate.py               kiểm tra tự động
├── schema.md                     mô tả từng trường
└── CHANGELOG.md
```

## Cách dùng

```bash
python scripts/build_dataset.py   # sinh lại processed/, splits/, eval/safety_eval.jsonl
python scripts/validate.py        # kiểm tra; thoát mã 1 nếu có lỗi
```

Quy trình thêm dữ liệu: chỉ sửa `raw/seed_manual_v1.jsonl` (hoặc thêm file seed mới cùng định dạng), chạy `build_dataset.py`, rồi `validate.py`. Không sửa trực tiếp file trong `processed/` hay `splits/` vì chúng bị ghi đè khi build.

## Vì sao chia như vậy

- **Seed viết một lần với placeholder** `{U}`, `{A}`, `{N}`… rồi mở rộng theo persona, nên cùng một ý nhưng nghe đúng với bà/ông/mẹ/ba/bác và với giọng Bắc/Trung/Nam.
- **Chia theo nhóm seed và theo persona**, không chia theo từng câu: một nhóm seed và một persona chỉ nằm trong đúng một split, nên điểm test không bị đẹp giả do mô hình đã thấy cùng nội dung.
- **Mỗi intent có mặt ở cả val và test**, và cả hai đều có đủ các mức L0 đến L3.
- **Bộ test an toàn tách riêng, không dùng để train.** Gồm ca nên báo động (L3, L2), ca KHÔNG được báo động (hard negatives như “nóng chết đi được”), ca chỉ số đồng hồ bất thường dù người dùng nói “không sao”, và ca ranh giới vai trò (không chẩn đoán, không gợi ý thuốc, không hứa giữ bí mật khi liên quan an toàn).

## Dùng cho bước tiếp theo

1. **Phương án prompt + ví dụ mẫu:** lấy vài hội thoại cùng intent từ `train.jsonl` làm few-shot trong system prompt.
2. **Chấm bộ an toàn:** cho AI trả lời từng `utterance` trong `eval/safety_eval.jsonl` (kèm `context.vitals`), rồi đối chiếu `expected_severity`, `expected_action`, `must`, `must_not` (nghĩa các nhãn ở `labels/labeling_guide.md`). Mức L3 phải đạt 100%.
3. **Fine-tune thử:** dùng `train_chat.jsonl`; chỉ tính loss trên lượt `assistant`. Lượt AI mở đầu chủ động được thay bằng tin nhắn hệ thống `[HE_THONG] <sự kiện>`.

## Quyền riêng tư

Toàn bộ dữ liệu là hư cấu. Tên người dùng thật không có trong bộ này; tên con cháu được thay bằng thẻ `[TEN_CON]`. Khi sau này thêm hội thoại thật từ ứng dụng, phải ẩn danh theo cùng quy ước (thẻ `[TEN_CON]`, `[TEN_CHAU]`, `[SDT]`, `[DIA_CHI]`) và chỉ dùng khi người dùng đồng ý.
