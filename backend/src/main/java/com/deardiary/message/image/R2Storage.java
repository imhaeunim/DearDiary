package com.deardiary.message.image;

import java.net.URI;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

@Component
public class R2Storage {
	private final String endpoint, bucket, accessKey, secretKey, prefix;
	private S3Client s3Client;
	public R2Storage(@Value("${R2_ENDPOINT:}") String endpoint, @Value("${R2_BUCKET:}") String bucket,
		@Value("${R2_ACCESS_KEY_ID:}") String accessKey, @Value("${R2_SECRET_ACCESS_KEY:}") String secretKey,
		@Value("${R2_PREFIX:letter/}") String prefix) {
		this.endpoint = endpoint; this.bucket = bucket; this.accessKey = accessKey; this.secretKey = secretKey;
		this.prefix = prefix.endsWith("/") ? prefix : prefix + "/";
	}
	public String key(java.util.UUID id) { return prefix + id; }
	private synchronized S3Client client() {
		if (s3Client != null) return s3Client;
		if (endpoint.isBlank() || bucket.isBlank() || accessKey.isBlank() || secretKey.isBlank())
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Image storage is not configured");
		URI uri = URI.create(endpoint);
		if (!"https".equalsIgnoreCase(uri.getScheme())) throw new IllegalStateException("R2 endpoint must use HTTPS");
		s3Client = S3Client.builder().endpointOverride(uri).region(Region.of("auto"))
			.credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
			.serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).chunkedEncodingEnabled(false).build()).build();
		return s3Client;
	}
	public void put(String key, byte[] bytes, String contentType) {
		client().putObject(b -> b.bucket(bucket).key(key).contentType(contentType), RequestBody.fromBytes(bytes));
	}
	public byte[] get(String key) {
		return client().getObjectAsBytes(b -> b.bucket(bucket).key(key)).asByteArray();
	}
	public void delete(String key) {
		client().deleteObject(b -> b.bucket(bucket).key(key));
	}
	@PreDestroy
	public synchronized void close() {
		if (s3Client != null) s3Client.close();
	}
}
