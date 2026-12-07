import 'package:carenest_mobile/core/network/api_client.dart';
import 'package:carenest_mobile/features/booking/booking_model.dart';

/// Dịch vụ đặt lịch chăm sóc qua `/api/v1/bookings`.
class BookingService {
  BookingService({ApiClient? apiClient})
      : _apiClient = apiClient ?? ApiClient();

  final ApiClient _apiClient;

  Future<List<BookingModel>> getBookings() async {
    final Map<String, dynamic> response = await _apiClient.get('/bookings');
    final List<dynamic> items = (response['data'] as List<dynamic>?) ?? const [];
    return items
        .map((dynamic e) => BookingModel.fromJson(e as Map<String, dynamic>))
        .toList();
  }

  Future<BookingModel> createBooking(Map<String, dynamic> payload) async {
    final Map<String, dynamic> response =
        await _apiClient.post('/bookings', body: payload);
    return BookingModel.fromJson(
      (response['data'] as Map<String, dynamic>?) ?? response,
    );
  }
}
