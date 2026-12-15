import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:pdfx/pdfx.dart';

import 'package:carenest_mobile/core/constants/app_colors.dart';
import 'package:carenest_mobile/core/constants/app_text_styles.dart';
import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/caregiver_work/caregiver_job_labels.dart';
import 'package:carenest_mobile/shared/widgets/auth_ui.dart';

class CaregiverSubmittedProfileScreen extends StatefulWidget {
  const CaregiverSubmittedProfileScreen({super.key, required this.client});

  final ApiClient client;

  @override
  State<CaregiverSubmittedProfileScreen> createState() =>
      _CaregiverSubmittedProfileScreenState();
}

class _CaregiverSubmittedProfileScreenState
    extends State<CaregiverSubmittedProfileScreen> {
  static const _path = '/caregiver-profiles/me';
  static const _documents = {
    'CERTIFICATE': 'Chứng chỉ chuyên môn',
    'CRIMINAL_RECORD': 'Lý lịch tư pháp',
    'CV': 'CV',
    'LABOR_CONTRACT': 'Hợp đồng lao động',
  };

  late Future<Map<String, dynamic>> _profile = widget.client.get(_path);

  List<String> _values(Object? value) =>
      value is List ? value.whereType<String>().toList() : const [];

  void _openDocument(String profileId, MapEntry<String, String> document) {
    Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (_) => _SubmittedDocumentScreen(
          client: widget.client,
          title: document.value,
          path:
              '/caregiver-profiles/${Uri.encodeComponent(profileId)}/documents/${document.key}',
        ),
      ),
    );
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    backgroundColor: AppColors.background,
    appBar: AppBar(
      title: const Text('Hồ sơ & Giấy tờ'),
      titleTextStyle: AppTextStyles.heading2,
      backgroundColor: AppColors.card,
    ),
    body: FutureBuilder<Map<String, dynamic>>(
      future: _profile,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        final profile = snapshot.data;
        if (profile == null || profile['id'] is! String) {
          return Center(
            child: TextButton(
              onPressed: () =>
                  setState(() => _profile = widget.client.get(_path)),
              child: const Text('Không tải được hồ sơ. Thử lại'),
            ),
          );
        }
        final documents = _values(profile['documents']);
        final skills = _values(profile['skills']);
        final specialties = _values(profile['specialtyGroups']);
        final groups = caregiverSpecialtyGroups
            .where((group) => specialties.contains(group.code))
            .map((group) => group.label);
        final years = profile['experienceYears'];
        return ListView(
          padding: const EdgeInsets.all(16),
          children: [
            _section('Thông tin hồ sơ', [
              _field('Họ tên', profile['fullName']),
              _field('Số điện thoại', profile['phone']),
              _field('Giới thiệu', profile['personalBio']),
              _field('Khu vực làm việc', profile['preferredWorkArea']),
            ]),
            const SizedBox(height: 12),
            _section('Chuyên môn', [
              _field('Kinh nghiệm', years == null ? null : '$years năm'),
              _field('Kỹ năng', skills.join(', ')),
              _field('Nhóm chuyên môn', groups.join(', ')),
            ]),
            const SizedBox(height: 12),
            _section('Giấy tờ đã nộp', [
              for (final document in _documents.entries)
                if (documents.contains(document.key))
                  Material(
                    type: MaterialType.transparency,
                    child: ListTile(
                      contentPadding: EdgeInsets.zero,
                      leading: const Icon(
                        Icons.description_outlined,
                        color: AppColors.primary,
                      ),
                      title: Text(document.value, style: AppTextStyles.body),
                      trailing: const Icon(Icons.chevron_right),
                      onTap: () =>
                          _openDocument(profile['id'] as String, document),
                    ),
                  ),
              if (!_documents.keys.any(documents.contains))
                const Text(
                  'Chưa có giấy tờ để xem.',
                  style: AppTextStyles.body,
                ),
            ]),
          ],
        );
      },
    ),
  );

  Widget _section(String title, List<Widget> children) => AuthCard(
    padding: const EdgeInsets.all(16),
    child: Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      spacing: 10,
      children: [
        Text(title, style: AppTextStyles.heading2),
        ...children,
      ],
    ),
  );

  Widget _field(String label, Object? value) {
    final text = value?.toString().trim() ?? '';
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(label, style: AppTextStyles.caption),
        Text(text.isEmpty ? 'Chưa cập nhật' : text, style: AppTextStyles.body),
      ],
    );
  }
}

class _SubmittedDocumentScreen extends StatefulWidget {
  const _SubmittedDocumentScreen({
    required this.client,
    required this.title,
    required this.path,
  });

  final ApiClient client;
  final String title;
  final String path;

  @override
  State<_SubmittedDocumentScreen> createState() =>
      _SubmittedDocumentScreenState();
}

class _SubmittedDocumentScreenState extends State<_SubmittedDocumentScreen> {
  late Future<Uint8List> _file = widget.client.getBytes(widget.path);

  @override
  Widget build(BuildContext context) => Scaffold(
    backgroundColor: AppColors.background,
    appBar: AppBar(
      title: Text(widget.title),
      titleTextStyle: AppTextStyles.heading2,
      backgroundColor: AppColors.card,
    ),
    body: FutureBuilder<Uint8List>(
      future: _file,
      builder: (context, snapshot) {
        if (snapshot.connectionState != ConnectionState.done) {
          return const Center(child: CircularProgressIndicator());
        }
        final bytes = snapshot.data;
        if (bytes == null || bytes.isEmpty) {
          return Center(
            child: TextButton(
              onPressed: () =>
                  setState(() => _file = widget.client.getBytes(widget.path)),
              child: const Text('Không tải được giấy tờ. Thử lại'),
            ),
          );
        }
        if (bytes.length >= 4 &&
            bytes[0] == 0x25 &&
            bytes[1] == 0x50 &&
            bytes[2] == 0x44 &&
            bytes[3] == 0x46) {
          return _PdfDocumentView(bytes);
        }
        return Center(
          child: InteractiveViewer(
            child: Image.memory(
              bytes,
              fit: BoxFit.contain,
              errorBuilder: (_, _, _) =>
                  const Text('Không thể xem giấy tờ này.'),
            ),
          ),
        );
      },
    ),
  );
}

class _PdfDocumentView extends StatefulWidget {
  const _PdfDocumentView(this.bytes);

  final Uint8List bytes;

  @override
  State<_PdfDocumentView> createState() => _PdfDocumentViewState();
}

class _PdfDocumentViewState extends State<_PdfDocumentView> {
  late final _controller = PdfControllerPinch(
    document: PdfDocument.openData(widget.bytes),
  );

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => PdfViewPinch(
    controller: _controller,
    builders: PdfViewPinchBuilders<DefaultBuilderOptions>(
      options: const DefaultBuilderOptions(),
      documentLoaderBuilder: (_) =>
          const Center(child: CircularProgressIndicator()),
      errorBuilder: (_, _) =>
          const Center(child: Text('Không thể mở tệp PDF.')),
    ),
  );
}
