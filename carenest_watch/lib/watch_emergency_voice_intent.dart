/// Bộ phân loại ý định giọng nói tiếng Việt dùng chung cho phạm vi Tùng (UC-15, UC-17, UC-23) trên carenest_watch.
enum EmergencyVerifyIntent {
  safe,
  needHelp,
  unknown,
}

abstract final class WatchEmergencyVoiceIntent {
  static String normalize(String raw) {
    final String lower = raw.toLowerCase().trim();
    const Map<String, String> map = <String, String>{
      'à': 'a', 'á': 'a', 'ả': 'a', 'ã': 'a', 'ạ': 'a',
      'ă': 'a', 'ằ': 'a', 'ắ': 'a', 'ẳ': 'a', 'ẵ': 'a', 'ặ': 'a',
      'â': 'a', 'ầ': 'a', 'ấ': 'a', 'ẩ': 'a', 'ẫ': 'a', 'ậ': 'a',
      'đ': 'd',
      'è': 'e', 'é': 'e', 'ẻ': 'e', 'ẽ': 'e', 'ẹ': 'e',
      'ê': 'e', 'ề': 'e', 'ế': 'e', 'ể': 'e', 'ễ': 'e', 'ệ': 'e',
      'ì': 'i', 'í': 'i', 'ỉ': 'i', 'ĩ': 'i', 'ị': 'i',
      'ò': 'o', 'ó': 'o', 'ỏ': 'o', 'õ': 'o', 'ọ': 'o',
      'ô': 'o', 'ồ': 'o', 'ố': 'o', 'ổ': 'o', 'ỗ': 'o', 'ộ': 'o',
      'ơ': 'o', 'ờ': 'o', 'ớ': 'o', 'ở': 'o', 'ỡ': 'o', 'ợ': 'o',
      'ù': 'u', 'ú': 'u', 'ủ': 'u', 'ũ': 'u', 'ụ': 'u',
      'ư': 'u', 'ừ': 'u', 'ứ': 'u', 'ử': 'u', 'ữ': 'u', 'ự': 'u',
      'ỳ': 'y', 'ý': 'y', 'ỷ': 'y', 'ỹ': 'y', 'ỵ': 'y',
    };
    final StringBuffer out = StringBuffer();
    for (int i = 0; i < lower.length; i++) {
      final String ch = lower[i];
      out.write(map[ch] ?? ch);
    }
    return out.toString().replaceAll(RegExp(r'\s+'), ' ').trim();
  }

  static const List<String> _needHelpKeywords = <String>[
    'can giup',
    'giup',
    'cuu',
    'bi dau',
    'dau qua',
    'dau nguc',
    'dau tim',
    'dau dau',
    'dau bung',
    'dau chan',
    'dau lung',
    'met',
    'kho tho',
    'nga',
    'chong mat',
    'khong on',
    'chua on',
    'nguy hiem',
    'cap cuu',
    '115',
    'goi con',
    'goi nguoi nha',
    'te qua',
  ];

  static const List<String> _safeKeywords = <String>[
    'toi on',
    'bac on',
    'on roi',
    'khong sao',
    'binh thuong',
    'khoe',
    'bam nham',
    'nham thoi',
    'an toan',
    'van on',
    'ok',
  ];

  static const List<String> _endVoiceKeywords = <String>[
    'xong roi',
    'tat di',
    'ket thuc',
    'ngung di',
    'cam on chau',
    'thoi duoc roi',
  ];

  static EmergencyVerifyIntent classifyVerificationReply(String raw) {
    final String lower = raw.toLowerCase().trim();
    final String norm = normalize(raw);
    if (norm.isEmpty) return EmergencyVerifyIntent.unknown;
    if (lower.contains('đau') || _needHelpKeywords.any((String k) => norm.contains(k))) {
      return EmergencyVerifyIntent.needHelp;
    }
    if (_safeKeywords.any((String k) => norm.contains(k))) {
      return EmergencyVerifyIntent.safe;
    }
    return EmergencyVerifyIntent.unknown;
  }

  static bool isEndVoiceSupportPhrase(String raw) {
    final String norm = normalize(raw);
    if (norm.isEmpty) return false;
    return _endVoiceKeywords.any((String k) => norm.contains(k));
  }

  /// So khớp câu nói với danh sách từ khóa SOS/bệnh viện cấu hình động từ Backend (không hardcode).
  static bool matchesDynamicSosKeyword(
    String raw,
    List<String> configuredKeywords,
  ) {
    final String normTranscript = normalize(raw);
    if (normTranscript.isEmpty || configuredKeywords.isEmpty) return false;
    for (final String keyword in configuredKeywords) {
      final String normKeyword = normalize(keyword);
      if (normKeyword.isNotEmpty && normTranscript.contains(normKeyword)) {
        return true;
      }
    }
    return false;
  }
}
