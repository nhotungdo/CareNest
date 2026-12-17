class EmergencyContactModel {
  const EmergencyContactModel({
    required this.name,
    required this.phone,
    this.relationship,
    this.isPrimary = false,
    this.note,
  });

  final String name;
  final String? relationship;
  final String phone;
  final bool isPrimary;
  final String? note;

  factory EmergencyContactModel.fromJson(Map<String, dynamic> json) {
    return EmergencyContactModel(
      name: (json['name'] ?? '').toString(),
      relationship: json['relationship'] as String?,
      phone: (json['phone'] ?? '').toString(),
      isPrimary: (json['isPrimary'] as bool?) ?? false,
      note: json['note'] as String?,
    );
  }

  Map<String, dynamic> toJson() {
    return <String, dynamic>{
      'name': name,
      'relationship': relationship,
      'phone': phone,
      'isPrimary': isPrimary,
      if (note != null && note!.isNotEmpty) 'note': note,
    };
  }
}

class GuardianLinkModel {
  const GuardianLinkModel({
    required this.id,
    required this.fullName,
    required this.phone,
    this.relationship = 'Người giám hộ',
    this.isPrimary = false,
  });

  final String id;
  final String fullName;
  final String phone;
  final String relationship;
  final bool isPrimary;

  factory GuardianLinkModel.fromJson(Map<String, dynamic> json) {
    return GuardianLinkModel(
      id: (json['id'] ?? '').toString(),
      fullName: (json['fullName'] ?? '').toString(),
      phone: (json['phone'] ?? '').toString(),
      relationship: (json['relationship'] ?? 'Người giám hộ').toString(),
      isPrimary: (json['isPrimary'] as bool?) ?? false,
    );
  }
}

class ElderProfileModel {
  const ElderProfileModel({
    required this.id,
    required this.fullName,
    required this.gender,
    required this.profileStatus,
    this.accountStatus = 'ACTIVE',
    this.phone,
    this.dateOfBirth,
    this.relationshipWithFamily,
    this.homeAddress,
    this.homePoint,
    this.medicalHistoryNotes,
    this.localEmergencyPhone,
    this.selfRegistered = false,
    this.familyMemberId,
    this.familyMemberName,
    this.familyMemberPhone,
    this.assignedStaffId,
    this.assignedStaffName,
    this.emergencyContacts = const <EmergencyContactModel>[],
    this.guardians = const <GuardianLinkModel>[],
  });

  final String id;
  final String fullName;
  final String? phone;
  final String? dateOfBirth;
  final String gender;
  final String? relationshipWithFamily;
  final String? homeAddress;
  final Map<String, dynamic>? homePoint;
  final String? medicalHistoryNotes;
  final String? localEmergencyPhone;
  final String profileStatus;
  final String accountStatus;
  final bool selfRegistered;
  final String? familyMemberId;
  final String? familyMemberName;
  final String? familyMemberPhone;
  final String? assignedStaffId;
  final String? assignedStaffName;
  final List<EmergencyContactModel> emergencyContacts;
  final List<GuardianLinkModel> guardians;

  /// Chuẩn hóa tên Người cao tuổi tự động thêm "Ông " (Nam) hoặc "Bà " (Nữ) ở trước.
  static String formatHonorificName(String rawName, String gender) {
    final String trimmed = rawName.trim();
    if (trimmed.isEmpty) {
      return '';
    }
    final String lower = trimmed.toLowerCase();
    String core = trimmed;
    if (lower.startsWith('ông ')) {
      core = trimmed.substring(4).trim();
    } else if (lower.startsWith('bà ')) {
      core = trimmed.substring(3).trim();
    } else if (lower.startsWith('bác ')) {
      core = trimmed.substring(4).trim();
    }
    if (core.isEmpty) {
      core = trimmed;
    }
    if (gender == 'MALE') {
      return 'Ông $core';
    }
    if (gender == 'FEMALE') {
      return 'Bà $core';
    }
    return core;
  }

  factory ElderProfileModel.fromJson(Map<String, dynamic> json) {
    final String rawGender = (json['gender'] ?? 'FEMALE').toString();
    final String rawName = (json['fullName'] ?? '').toString();
    final String? famId = json['familyMemberId'] as String?;
    final Object? rawContacts = json['emergencyContacts'];
    final List<EmergencyContactModel> parsedContacts = rawContacts is List
        ? rawContacts
            .whereType<Map<String, dynamic>>()
            .map(EmergencyContactModel.fromJson)
            .where((EmergencyContactModel c) => c.phone.isNotEmpty)
            .toList()
        : const <EmergencyContactModel>[];
    final Object? rawGuardians = json['guardians'];
    final List<GuardianLinkModel> parsedGuardians = rawGuardians is List
        ? rawGuardians
            .whereType<Map<String, dynamic>>()
            .map(GuardianLinkModel.fromJson)
            .where((GuardianLinkModel g) => g.fullName.isNotEmpty || g.phone.isNotEmpty)
            .toList()
        : const <GuardianLinkModel>[];

    return ElderProfileModel(
      id: (json['id'] ?? '').toString(),
      fullName: rawName.isEmpty ? '' : formatHonorificName(rawName, rawGender),
      phone: json['phone'] as String?,
      dateOfBirth: json['dateOfBirth'] as String?,
      gender: rawGender,
      relationshipWithFamily: json['relationshipWithFamily'] as String?,
      homeAddress: json['homeAddress'] as String?,
      homePoint: json['homePoint'] as Map<String, dynamic>?,
      medicalHistoryNotes: json['medicalHistoryNotes'] as String?,
      localEmergencyPhone: json['localEmergencyPhone'] as String?,
      profileStatus: (json['profileStatus'] ?? 'ACTIVE').toString(),
      accountStatus: (json['accountStatus'] ?? 'ACTIVE').toString(),
      selfRegistered: (json['selfRegistered'] as bool?) ?? (famId == null && parsedGuardians.isEmpty),
      familyMemberId: famId,
      familyMemberName: json['familyMemberName'] as String?,
      familyMemberPhone: json['familyMemberPhone'] as String?,
      assignedStaffId: json['assignedStaffId'] as String?,
      assignedStaffName: json['assignedStaffName'] as String?,
      emergencyContacts: parsedContacts,
      guardians: parsedGuardians,
    );
  }

  String get displayName => formatHonorificName(fullName, gender);

  String get honorificWord => gender == 'MALE' ? 'Ông' : 'Bà';

  String get genderLabel {
    switch (gender) {
      case 'MALE':
        return 'Nam';
      case 'FEMALE':
        return 'Nữ';
      default:
        return 'Khác';
    }
  }

  int? get age {
    if (dateOfBirth == null || dateOfBirth!.isEmpty) {
      return null;
    }
    final DateTime? dob = DateTime.tryParse(dateOfBirth!);
    if (dob == null) {
      return null;
    }
    final DateTime now = DateTime.now();
    int years = now.year - dob.year;
    if (now.month < dob.month ||
        (now.month == dob.month && now.day < dob.day)) {
      years--;
    }
    return years;
  }
}
