import 'package:flutter/material.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/core/network/carenest_session.dart';

/// Màn hình Đánh giá Sản phẩm AI & Caregiver theo Figma gốc (78:1115).
class FeedbackScreen extends StatefulWidget {
  const FeedbackScreen({super.key});

  @override
  State<FeedbackScreen> createState() => _FeedbackScreenState();
}

class _FeedbackScreenState extends State<FeedbackScreen> {
  int _tab = 0; // 0: Caregiver, 1: Sản phẩm AI
  int _stars = 5;
  final Set<String> _tags = <String>{'Chu đáo', 'Đúng giờ'};
  final TextEditingController _commentCtrl = TextEditingController();
  bool _submitting = false;

  @override
  void dispose() {
    _commentCtrl.dispose();
    super.dispose();
  }

  Future<void> _submitFeedback(List<String> tabTagChoices) async {
    if (_submitting) return;
    FocusScope.of(context).unfocus();

    final String category = _tab == 0 ? 'CAREGIVER' : 'AI';
    final List<String> selectedTabTags =
        tabTagChoices.where(_tags.contains).toList();
    final String comment = _commentCtrl.text.trim();
    final StringBuffer contentBuffer = StringBuffer('Đánh giá $_stars/5 sao');
    if (selectedTabTags.isNotEmpty) {
      contentBuffer.write(' (${selectedTabTags.join(', ')})');
    }
    if (comment.isNotEmpty) {
      contentBuffer.write(': $comment');
    }

    final ScaffoldMessengerState messenger = ScaffoldMessenger.of(context);
    setState(() => _submitting = true);
    try {
      await CareNestSession.instance.submitFeedback(
        contentBuffer.toString(),
        category: category,
      );
      if (!mounted) return;
      Navigator.of(context).maybePop();
      messenger
        ..hideCurrentSnackBar()
        ..showSnackBar(
          const SnackBar(
            content: Text('Đã gửi đánh giá và lưu vào hệ thống!'),
            behavior: SnackBarBehavior.floating,
          ),
        );
    } on ApiException catch (e) {
      if (!mounted) return;
      messenger
        ..hideCurrentSnackBar()
        ..showSnackBar(
          SnackBar(
            content: Text(e.message),
            backgroundColor: AppColors.danger,
            behavior: SnackBarBehavior.floating,
          ),
        );
    } finally {
      if (mounted) {
        setState(() => _submitting = false);
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final List<String> tagChoices = _tab == 0
        ? const <String>['Đúng giờ', 'Chu đáo', 'Sạch sẽ', 'Thân thiện']
        : const <String>[
            'Nhắc thuốc chuẩn',
            'Giọng nói rõ',
            'Cảnh báo nhanh',
            'Pin bền',
          ];

    return Scaffold(
      backgroundColor: AppColors.background,
      body: SafeArea(
        child: Column(
          children: [
            Container(
              padding: const EdgeInsets.fromLTRB(16, 14, 16, 14),
              decoration: const BoxDecoration(
                color: AppColors.card,
                border: Border(
                  bottom: BorderSide(color: Color(0x66BDC9C6)),
                ),
              ),
              child: Row(
                children: [
                  InkWell(
                    onTap: () => Navigator.of(context).maybePop(),
                    customBorder: const CircleBorder(),
                    child: Container(
                      width: 42,
                      height: 42,
                      decoration: const BoxDecoration(
                        color: Color(0xFFF1F4F3),
                        shape: BoxShape.circle,
                      ),
                      child: const Icon(
                        Icons.arrow_back_rounded,
                        size: 20,
                        color: AppColors.textPrimary,
                      ),
                    ),
                  ),
                  const SizedBox(width: 12),
                  const Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          'Đánh giá & Góp ý',
                          style: TextStyle(
                            fontSize: 20,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimary,
                          ),
                        ),
                        SizedBox(height: 2),
                        Text(
                          'Người chăm sóc & Thiết bị AI CareNest',
                          style: TextStyle(
                            fontSize: 12.5,
                            color: AppColors.textSecondary,
                          ),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            Expanded(
              child: SingleChildScrollView(
                padding: const EdgeInsets.all(16),
                child: Center(
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 440),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        Container(
                          padding: const EdgeInsets.all(5),
                          decoration: BoxDecoration(
                            color: const Color(0xFFF1F4F3),
                            borderRadius: BorderRadius.circular(16),
                          ),
                          child: Row(
                            children: [
                              Expanded(
                                child: InkWell(
                                  onTap: () => setState(() => _tab = 0),
                                  borderRadius: BorderRadius.circular(12),
                                  child: Container(
                                    height: 44,
                                    alignment: Alignment.center,
                                    decoration: BoxDecoration(
                                      color: _tab == 0
                                          ? AppColors.primary
                                          : Colors.transparent,
                                      borderRadius: BorderRadius.circular(12),
                                    ),
                                    child: Text(
                                      'Dịch vụ Người chăm sóc',
                                      style: TextStyle(
                                        fontSize: 13.5,
                                        fontWeight: FontWeight.w700,
                                        color: _tab == 0
                                            ? Colors.white
                                            : AppColors.textPrimary,
                                      ),
                                    ),
                                  ),
                                ),
                              ),
                              const SizedBox(width: 6),
                              Expanded(
                                child: InkWell(
                                  onTap: () => setState(() => _tab = 1),
                                  borderRadius: BorderRadius.circular(12),
                                  child: Container(
                                    height: 44,
                                    alignment: Alignment.center,
                                    decoration: BoxDecoration(
                                      color: _tab == 1
                                          ? AppColors.primary
                                          : Colors.transparent,
                                      borderRadius: BorderRadius.circular(12),
                                    ),
                                    child: Text(
                                      'Sản phẩm AI',
                                      style: TextStyle(
                                        fontSize: 13.5,
                                        fontWeight: FontWeight.w700,
                                        color: _tab == 1
                                            ? Colors.white
                                            : AppColors.textPrimary,
                                      ),
                                    ),
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 16),
                        Container(
                          padding: const EdgeInsets.all(17),
                          decoration: BoxDecoration(
                            color: AppColors.card,
                            borderRadius: BorderRadius.circular(20),
                            border: Border.all(color: AppColors.cardBorder),
                          ),
                          child: Column(
                            children: [
                              Text(
                                _tab == 0
                                    ? 'Đánh giá dịch vụ Người chăm sóc'
                                    : 'Đánh giá Đồng hồ AI & Hệ thống',
                                style: const TextStyle(
                                  fontSize: 16.5,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimary,
                                ),
                              ),
                              const SizedBox(height: 12),
                              Row(
                                mainAxisAlignment: MainAxisAlignment.center,
                                children: List<Widget>.generate(5, (int idx) {
                                  final int starValue = idx + 1;
                                  return IconButton(
                                    onPressed: () =>
                                        setState(() => _stars = starValue),
                                    icon: Icon(
                                      starValue <= _stars
                                          ? Icons.star_rounded
                                          : Icons.star_border_rounded,
                                      size: 34,
                                      color: const Color(0xFFF59E0B),
                                    ),
                                  );
                                }),
                              ),
                              const SizedBox(height: 10),
                              Wrap(
                                spacing: 8,
                                runSpacing: 8,
                                alignment: WrapAlignment.center,
                                children: tagChoices.map((String tag) {
                                  final bool selected = _tags.contains(tag);
                                  return InkWell(
                                    onTap: () {
                                      setState(() {
                                        if (selected) {
                                          _tags.remove(tag);
                                        } else {
                                          _tags.add(tag);
                                        }
                                      });
                                    },
                                    borderRadius: BorderRadius.circular(12),
                                    child: Container(
                                      padding: const EdgeInsets.symmetric(
                                        horizontal: 14,
                                        vertical: 10,
                                      ),
                                      decoration: BoxDecoration(
                                        color: selected
                                            ? AppColors.mintBadge
                                            : const Color(0xFFF1F4F3),
                                        borderRadius: BorderRadius.circular(12),
                                        border: Border.all(
                                          color: selected
                                              ? AppColors.primary
                                              : Colors.transparent,
                                        ),
                                      ),
                                      child: Text(
                                        tag,
                                        style: TextStyle(
                                          fontSize: 13,
                                          fontWeight: FontWeight.w600,
                                          color: selected
                                              ? AppColors.primary
                                              : AppColors.textPrimary,
                                        ),
                                      ),
                                    ),
                                  );
                                }).toList(),
                              ),
                              const SizedBox(height: 14),
                              TextField(
                                controller: _commentCtrl,
                                maxLines: 3,
                                style: AppTextStyles.inputText,
                                decoration: InputDecoration(
                                  hintText: _tab == 0
                                      ? 'Nhận xét về thái độ và chất lượng phục vụ của Người chăm sóc...'
                                      : 'Góp ý thêm về độ nhạy giọng nói và cảnh báo AI...',
                                  hintStyle: AppTextStyles.inputHint,
                                  filled: true,
                                  fillColor: const Color(0xFFF7FAF8),
                                  border: OutlineInputBorder(
                                    borderRadius: BorderRadius.circular(14),
                                    borderSide: const BorderSide(
                                      color: AppColors.cardBorder,
                                    ),
                                  ),
                                  enabledBorder: OutlineInputBorder(
                                    borderRadius: BorderRadius.circular(14),
                                    borderSide: const BorderSide(
                                      color: AppColors.cardBorder,
                                    ),
                                  ),
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
            Container(
              padding: const EdgeInsets.fromLTRB(16, 12, 16, 14),
              color: AppColors.card,
              child: SafeArea(
                top: false,
                child: SizedBox(
                  width: double.infinity,
                  height: 52,
                  child: ElevatedButton(
                    onPressed: _submitting ? null : () => _submitFeedback(tagChoices),
                    style: ElevatedButton.styleFrom(
                      backgroundColor: AppColors.primary,
                      foregroundColor: Colors.white,
                      elevation: 0,
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(16),
                      ),
                      textStyle: AppTextStyles.button,
                    ),
                    child: Text(_submitting ? 'Đang gửi...' : 'Gửi đánh giá'),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
