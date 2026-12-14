using System.IO;
using System.Runtime.InteropServices;
using System.Runtime.Serialization;
using System.Text;
using Mono.Security.Authenticode;
using Mono.Security.X509;

namespace System.Security.Cryptography.X509Certificates;

/// <summary>Provides methods that help you use X.509 v.3 certificates.</summary>
[Serializable]
[MonoTODO("X509ContentType.SerializedCert isn't supported (anywhere in the class)")]
[ComVisible(true)]
public class X509Certificate : ISerializable, IDeserializationCallback
{
	internal struct CertificateContext
	{
		public uint dwCertEncodingType;

		public IntPtr pbCertEncoded;

		public uint cbCertEncoded;

		public IntPtr pCertInfo;

		public IntPtr hCertStore;
	}

	private Mono.Security.X509.X509Certificate x509;

	private bool hideDates;

	private byte[] cachedCertificateHash;

	private string issuer_name;

	private string subject_name;

	/// <summary>Gets the name of the certificate authority that issued the X.509v3 certificate.</summary>
	/// <returns>The name of the certificate authority that issued the X.509v3 certificate.</returns>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">The certificate handle is invalid.</exception>
	public string Issuer
	{
		get
		{
			if (x509 == null)
			{
				throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
			}
			if (issuer_name == null)
			{
				issuer_name = X501.ToString(x509.GetIssuerName(), reversed: true, ", ", quotes: true);
			}
			return issuer_name;
		}
	}

	/// <summary>Gets the subject distinguished name from the certificate.</summary>
	/// <returns>The subject distinguished name from the certificate.</returns>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">The certificate handle is invalid.</exception>
	public string Subject
	{
		get
		{
			if (x509 == null)
			{
				throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
			}
			if (subject_name == null)
			{
				subject_name = X501.ToString(x509.GetSubjectName(), reversed: true, ", ", quotes: true);
			}
			return subject_name;
		}
	}

	/// <summary>Gets a handle to a Microsoft Cryptographic API certificate context described by an unmanaged PCCERT_CONTEXT structure. </summary>
	/// <returns>An <see cref="T:System.IntPtr" /> structure that represents an unmanaged PCCERT_CONTEXT structure.</returns>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.SecurityPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="UnmanagedCode" />
	/// </PermissionSet>
	[ComVisible(false)]
	public IntPtr Handle => IntPtr.Zero;

	internal X509Certificate(byte[] data, bool dates)
	{
		if (data != null)
		{
			Import(data, (string)null, X509KeyStorageFlags.DefaultKeySet);
			hideDates = !dates;
		}
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class defined from a sequence of bytes representing an X.509v3 certificate.</summary>
	/// <param name="data">A byte array containing data from an X.509 certificate.</param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="rawData" /> parameter is null.-or-The length of the <paramref name="rawData" /> parameter is 0.</exception>
	public X509Certificate(byte[] data)
		: this(data, dates: true)
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using a handle to an unmanaged PCCERT_CONTEXT structure.</summary>
	/// <param name="handle">A handle to an unmanaged PCCERT_CONTEXT structure.</param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The handle parameter does not represent a valid PCCERT_CONTEXT structure.</exception>
	public X509Certificate(IntPtr handle)
	{
		if (handle == IntPtr.Zero)
		{
			throw new ArgumentException("Invalid handle.");
		}
		throw new NotSupportedException();
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using another <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class.</summary>
	/// <param name="cert">A <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class from which to initialize this class. </param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentNullException">The value of the <paramref name="cert" /> parameter is null.</exception>
	public X509Certificate(X509Certificate cert)
	{
		if (cert == null)
		{
			throw new ArgumentNullException("cert");
		}
		if (cert != null)
		{
			byte[] rawCertData = cert.GetRawCertData();
			if (rawCertData != null)
			{
				x509 = new Mono.Security.X509.X509Certificate(rawCertData);
			}
			hideDates = false;
		}
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class. </summary>
	public X509Certificate()
	{
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using a byte array and a password.</summary>
	/// <param name="rawData">A byte array containing data from an X.509 certificate.</param>
	/// <param name="password">The password required to access the X.509 certificate data.</param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="rawData" /> parameter is null.-or-The length of the <paramref name="rawData" /> parameter is 0.</exception>
	public X509Certificate(byte[] rawData, string password)
	{
		Import(rawData, password, X509KeyStorageFlags.DefaultKeySet);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using a byte array and a password.</summary>
	/// <param name="rawData">A byte array that contains data from an X.509 certificate.</param>
	/// <param name="password">The password required to access the X.509 certificate data.</param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="rawData" /> parameter is null.-or-The length of the <paramref name="rawData" /> parameter is 0.</exception>
	[MonoTODO("SecureString support is incomplete")]
	public X509Certificate(byte[] rawData, SecureString password)
	{
		Import(rawData, password, X509KeyStorageFlags.DefaultKeySet);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using a byte array, a password, and a key storage flag.</summary>
	/// <param name="rawData">A byte array containing data from an X.509 certificate. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <param name="keyStorageFlags">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509KeyStorageFlags" /> values. </param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="rawData" /> parameter is null.-or-The length of the <paramref name="rawData" /> parameter is 0.</exception>
	public X509Certificate(byte[] rawData, string password, X509KeyStorageFlags keyStorageFlags)
	{
		Import(rawData, password, keyStorageFlags);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using a byte array, a password, and a key storage flag.</summary>
	/// <param name="rawData">A byte array that contains data from an X.509 certificate. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <param name="keyStorageFlags">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509KeyStorageFlags" /> values that controls where and how to import the private key. </param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="rawData" /> parameter is null.-or-The length of the <paramref name="rawData" /> parameter is 0.</exception>
	[MonoTODO("SecureString support is incomplete")]
	public X509Certificate(byte[] rawData, SecureString password, X509KeyStorageFlags keyStorageFlags)
	{
		Import(rawData, password, keyStorageFlags);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using the name of a PKCS7 signed file. </summary>
	/// <param name="fileName">The name of a PKCS7 signed file.</param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="fileName" /> parameter is null.</exception>
	public X509Certificate(string fileName)
	{
		Import(fileName, (string)null, X509KeyStorageFlags.DefaultKeySet);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using the name of a PKCS7 signed file and a password to access the certificate.</summary>
	/// <param name="fileName">The name of a PKCS7 signed file. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="fileName" /> parameter is null.</exception>
	public X509Certificate(string fileName, string password)
	{
		Import(fileName, password, X509KeyStorageFlags.DefaultKeySet);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using a certificate file name and a password.</summary>
	/// <param name="fileName">The name of a certificate file. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="fileName" /> parameter is null.</exception>
	[MonoTODO("SecureString support is incomplete")]
	public X509Certificate(string fileName, SecureString password)
	{
		Import(fileName, password, X509KeyStorageFlags.DefaultKeySet);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using the name of a PKCS7 signed file, a password to access the certificate, and a key storage flag. </summary>
	/// <param name="fileName">The name of a PKCS7 signed file. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <param name="keyStorageFlags">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509KeyStorageFlags" /> values. </param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="fileName" /> parameter is null.</exception>
	public X509Certificate(string fileName, string password, X509KeyStorageFlags keyStorageFlags)
	{
		Import(fileName, password, keyStorageFlags);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using a certificate file name, a password, and a key storage flag. </summary>
	/// <param name="fileName">The name of a certificate file. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <param name="keyStorageFlags">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509KeyStorageFlags" /> values that controls where and how to import the private key. </param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	/// <exception cref="T:System.ArgumentException">The <paramref name="fileName" /> parameter is null.</exception>
	[MonoTODO("SecureString support is incomplete")]
	public X509Certificate(string fileName, SecureString password, X509KeyStorageFlags keyStorageFlags)
	{
		Import(fileName, password, keyStorageFlags);
	}

	/// <summary>Initializes a new instance of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> class using a <see cref="T:System.Runtime.Serialization.SerializationInfo" /> object and a <see cref="T:System.Runtime.Serialization.StreamingContext" /> structure.</summary>
	/// <param name="info">A <see cref="T:System.Runtime.Serialization.SerializationInfo" /> object that describes serialization information.</param>
	/// <param name="context">A <see cref="T:System.Runtime.Serialization.StreamingContext" /> structure that describes how serialization should be performed.</param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	public X509Certificate(SerializationInfo info, StreamingContext context)
	{
		byte[] rawData = (byte[])info.GetValue("RawData", typeof(byte[]));
		Import(rawData, (string)null, X509KeyStorageFlags.DefaultKeySet);
	}

	/// <summary>Implements the <see cref="T:System.Runtime.Serialization.ISerializable" /> interface and is called back by the deserialization event when deserialization is complete.  </summary>
	/// <param name="sender">The source of the deserialization event.</param>
	void IDeserializationCallback.OnDeserialization(object sender)
	{
	}

	/// <summary>Gets serialization information with all the data needed to recreate an instance of the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object.</summary>
	/// <param name="info">The object to populate with serialization information.</param>
	/// <param name="context">The destination context of the serialization.</param>
	void ISerializable.GetObjectData(SerializationInfo info, StreamingContext context)
	{
		info.AddValue("RawData", x509.RawData);
	}

	private string tostr(byte[] data)
	{
		if (data != null)
		{
			StringBuilder stringBuilder = new StringBuilder();
			for (int i = 0; i < data.Length; i++)
			{
				stringBuilder.Append(data[i].ToString("X2"));
			}
			return stringBuilder.ToString();
		}
		return null;
	}

	/// <summary>Creates an X.509v3 certificate using the name of a PKCS7 signed file.</summary>
	/// <returns>The newly created X.509 certificate.</returns>
	/// <param name="filename">The path of the PKCS7 signed file from which to create the X.509 certificate. </param>
	/// <exception cref="T:System.ArgumentException">The <paramref name="filename" /> parameter is null. </exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.KeyContainerPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Create" />
	/// </PermissionSet>
	public static X509Certificate CreateFromCertFile(string filename)
	{
		byte[] data = Load(filename);
		return new X509Certificate(data);
	}

	/// <summary>Creates an X.509v3 certificate from the specified signed file.</summary>
	/// <returns>The newly created X.509 certificate.</returns>
	/// <param name="filename">The path of the signed file from which to create the X.509 certificate. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.KeyContainerPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Create" />
	/// </PermissionSet>
	[MonoTODO("Incomplete - minimal validation in this version")]
	public static X509Certificate CreateFromSignedFile(string filename)
	{
		try
		{
			AuthenticodeDeformatter authenticodeDeformatter = new AuthenticodeDeformatter(filename);
			if (authenticodeDeformatter.SigningCertificate != null)
			{
				return new X509Certificate(authenticodeDeformatter.SigningCertificate.RawData);
			}
		}
		catch (SecurityException)
		{
			throw;
		}
		catch (Exception inner)
		{
			string text = Locale.GetText("Couldn't extract digital signature from {0}.", filename);
			throw new COMException(text, inner);
		}
		throw new CryptographicException(Locale.GetText("{0} isn't signed.", filename));
	}

	private void InitFromHandle(IntPtr handle)
	{
		if (handle != IntPtr.Zero)
		{
			CertificateContext certificateContext = (CertificateContext)Marshal.PtrToStructure(handle, typeof(CertificateContext));
			byte[] array = new byte[certificateContext.cbCertEncoded];
			Marshal.Copy(certificateContext.pbCertEncoded, array, 0, (int)certificateContext.cbCertEncoded);
			x509 = new Mono.Security.X509.X509Certificate(array);
		}
	}

	/// <summary>Compares two <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> objects for equality.</summary>
	/// <returns>true if the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object is equal to the object specified by the <paramref name="other" /> parameter; otherwise, false.</returns>
	/// <param name="other">An <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object to compare to the current object.</param>
	public virtual bool Equals(X509Certificate other)
	{
		if (other == null)
		{
			return false;
		}
		if (other.x509 == null)
		{
			if (x509 == null)
			{
				return true;
			}
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		byte[] rawData = other.x509.RawData;
		if (rawData != null)
		{
			if (x509 == null)
			{
				return false;
			}
			if (x509.RawData == null)
			{
				return false;
			}
			if (rawData.Length == x509.RawData.Length)
			{
				for (int i = 0; i < rawData.Length; i++)
				{
					if (rawData[i] != x509.RawData[i])
					{
						return false;
					}
				}
				return true;
			}
			return false;
		}
		return x509 == null || x509.RawData == null;
	}

	/// <summary>Returns the hash value for the X.509v3 certificate as an array of bytes.</summary>
	/// <returns>The hash value for the X.509 certificate.</returns>
	public virtual byte[] GetCertHash()
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		if (cachedCertificateHash == null && x509 != null)
		{
			SHA1 sHA = SHA1.Create();
			cachedCertificateHash = sHA.ComputeHash(x509.RawData);
		}
		return cachedCertificateHash;
	}

	/// <summary>Returns the hash value for the X.509v3 certificate as a hexadecimal string.</summary>
	/// <returns>The hexadecimal string representation of the X.509 certificate hash value.</returns>
	public virtual string GetCertHashString()
	{
		return tostr(GetCertHash());
	}

	/// <summary>Returns the effective date of this X.509v3 certificate.</summary>
	/// <returns>The effective date for this X.509 certificate.</returns>
	public virtual string GetEffectiveDateString()
	{
		if (hideDates)
		{
			return null;
		}
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		return x509.ValidFrom.ToLocalTime().ToString();
	}

	/// <summary>Returns the expiration date of this X.509v3 certificate.</summary>
	/// <returns>The expiration date for this X.509 certificate.</returns>
	public virtual string GetExpirationDateString()
	{
		if (hideDates)
		{
			return null;
		}
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		return x509.ValidUntil.ToLocalTime().ToString();
	}

	/// <summary>Returns the name of the format of this X.509v3 certificate.</summary>
	/// <returns>The format of this X.509 certificate.</returns>
	public virtual string GetFormat()
	{
		return "X509";
	}

	/// <summary>Returns the hash code for the X.509v3 certificate as an integer.</summary>
	/// <returns>The hash code for the X.509 certificate as an integer.</returns>
	public override int GetHashCode()
	{
		if (x509 == null)
		{
			return 0;
		}
		if (cachedCertificateHash == null)
		{
			GetCertHash();
		}
		if (cachedCertificateHash != null && cachedCertificateHash.Length >= 4)
		{
			return (cachedCertificateHash[0] << 24) | (cachedCertificateHash[1] << 16) | (cachedCertificateHash[2] << 8) | cachedCertificateHash[3];
		}
		return 0;
	}

	/// <summary>Returns the name of the certification authority that issued the X.509v3 certificate.</summary>
	/// <returns>The name of the certification authority that issued the X.509 certificate.</returns>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">An error with the certificate occurs. For example:The certificate file does not exist.The certificate is invalid.The certificate's password is incorrect.</exception>
	[Obsolete("Use the Issuer property.")]
	public virtual string GetIssuerName()
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		return x509.IssuerName;
	}

	/// <summary>Returns the key algorithm information for this X.509v3 certificate.</summary>
	/// <returns>The key algorithm information for this X.509 certificate as a string.</returns>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">The certificate context is invalid.</exception>
	public virtual string GetKeyAlgorithm()
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		return x509.KeyAlgorithm;
	}

	/// <summary>Returns the key algorithm parameters for the X.509v3 certificate.</summary>
	/// <returns>The key algorithm parameters for the X.509 certificate as an array of bytes.</returns>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">The certificate context is invalid.</exception>
	public virtual byte[] GetKeyAlgorithmParameters()
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		byte[] keyAlgorithmParameters = x509.KeyAlgorithmParameters;
		if (keyAlgorithmParameters == null)
		{
			throw new CryptographicException(Locale.GetText("Parameters not part of the certificate"));
		}
		return keyAlgorithmParameters;
	}

	/// <summary>Returns the key algorithm parameters for the X.509v3 certificate.</summary>
	/// <returns>The key algorithm parameters for the X.509 certificate as a hexadecimal string.</returns>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">The certificate context is invalid.</exception>
	public virtual string GetKeyAlgorithmParametersString()
	{
		return tostr(GetKeyAlgorithmParameters());
	}

	/// <summary>Returns the name of the principal to which the certificate was issued.</summary>
	/// <returns>The name of the principal to which the certificate was issued.</returns>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">The certificate context is invalid.</exception>
	[Obsolete("Use the Subject property.")]
	public virtual string GetName()
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		return x509.SubjectName;
	}

	/// <summary>Returns the public key for the X.509v3 certificate.</summary>
	/// <returns>The public key for the X.509 certificate as an array of bytes.</returns>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">The certificate context is invalid.</exception>
	public virtual byte[] GetPublicKey()
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		return x509.PublicKey;
	}

	/// <summary>Returns the public key for the X.509v3 certificate.</summary>
	/// <returns>The public key for the X.509 certificate as a hexadecimal string.</returns>
	public virtual string GetPublicKeyString()
	{
		return tostr(GetPublicKey());
	}

	/// <summary>Returns the raw data for the entire X.509v3 certificate.</summary>
	/// <returns>A byte array containing the X.509 certificate data.</returns>
	public virtual byte[] GetRawCertData()
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		return x509.RawData;
	}

	/// <summary>Returns the raw data for the entire X.509v3 certificate.</summary>
	/// <returns>The X.509 certificate data as a hexadecimal string.</returns>
	public virtual string GetRawCertDataString()
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		return tostr(x509.RawData);
	}

	/// <summary>Returns the serial number of the X.509v3 certificate.</summary>
	/// <returns>The serial number of the X.509 certificate as an array of bytes.</returns>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">The certificate context is invalid.</exception>
	public virtual byte[] GetSerialNumber()
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		return x509.SerialNumber;
	}

	/// <summary>Returns the serial number of the X.509v3 certificate.</summary>
	/// <returns>The serial number of the X.509 certificate as a hexadecimal string.</returns>
	public virtual string GetSerialNumberString()
	{
		byte[] serialNumber = GetSerialNumber();
		Array.Reverse(serialNumber);
		return tostr(serialNumber);
	}

	/// <summary>Returns a string representation of the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object.</summary>
	/// <returns>A string representation of the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object.</returns>
	public override string ToString()
	{
		return base.ToString();
	}

	/// <summary>Returns a string representation of the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object, with extra information, if specified.</summary>
	/// <returns>A string representation of the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object.</returns>
	/// <param name="fVerbose">true to produce the verbose form of the string representation; otherwise, false. </param>
	public virtual string ToString(bool fVerbose)
	{
		if (!fVerbose || x509 == null)
		{
			return base.ToString();
		}
		string newLine = Environment.NewLine;
		StringBuilder stringBuilder = new StringBuilder();
		stringBuilder.AppendFormat("[Subject]{0}  {1}{0}{0}", newLine, Subject);
		stringBuilder.AppendFormat("[Issuer]{0}  {1}{0}{0}", newLine, Issuer);
		stringBuilder.AppendFormat("[Not Before]{0}  {1}{0}{0}", newLine, GetEffectiveDateString());
		stringBuilder.AppendFormat("[Not After]{0}  {1}{0}{0}", newLine, GetExpirationDateString());
		stringBuilder.AppendFormat("[Thumbprint]{0}  {1}{0}", newLine, GetCertHashString());
		stringBuilder.Append(newLine);
		return stringBuilder.ToString();
	}

	private static byte[] Load(string fileName)
	{
		byte[] array = null;
		using FileStream fileStream = File.OpenRead(fileName);
		array = new byte[fileStream.Length];
		fileStream.Read(array, 0, array.Length);
		fileStream.Close();
		return array;
	}

	/// <summary>Compares two <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> objects for equality.</summary>
	/// <returns>true if the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object is equal to the object specified by the <paramref name="other" /> parameter; otherwise, false.</returns>
	/// <param name="obj">An <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object to compare to the current object. </param>
	[ComVisible(false)]
	public override bool Equals(object obj)
	{
		if (obj is X509Certificate other)
		{
			return Equals(other);
		}
		return false;
	}

	/// <summary>Exports the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object to a byte array in a format described by one of the <see cref="T:System.Security.Cryptography.X509Certificates.X509ContentType" /> values. </summary>
	/// <returns>An array of bytes that represents the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object.</returns>
	/// <param name="contentType">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509ContentType" /> values that describes how to format the output data. </param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">A value other than <see cref="F:System.Security.Cryptography.X509Certificates.X509ContentType.Cert" />, <see cref="F:System.Security.Cryptography.X509Certificates.X509ContentType.SerializedCert" />, or <see cref="F:System.Security.Cryptography.X509Certificates.X509ContentType.Pkcs12" /> was passed to the <paramref name="contentType" /> parameter.-or-The certificate could not be exported.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.KeyContainerPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Open, Export" />
	/// </PermissionSet>
	[ComVisible(false)]
	[MonoTODO("X509ContentType.Pfx/Pkcs12 and SerializedCert are not supported")]
	public virtual byte[] Export(X509ContentType contentType)
	{
		return Export(contentType, (byte[])null);
	}

	/// <summary>Exports the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object to a byte array in a format described by one of the <see cref="T:System.Security.Cryptography.X509Certificates.X509ContentType" /> values, and using the specified password.</summary>
	/// <returns>An array of bytes that represents the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object.</returns>
	/// <param name="contentType">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509ContentType" /> values that describes how to format the output data.</param>
	/// <param name="password">The password required to access the X.509 certificate data.</param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">A value other than <see cref="F:System.Security.Cryptography.X509Certificates.X509ContentType.Cert" />, <see cref="F:System.Security.Cryptography.X509Certificates.X509ContentType.SerializedCert" />, or <see cref="F:System.Security.Cryptography.X509Certificates.X509ContentType.Pkcs12" /> was passed to the <paramref name="contentType" /> parameter.-or-The certificate could not be exported.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.KeyContainerPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Open, Export" />
	/// </PermissionSet>
	[ComVisible(false)]
	[MonoTODO("X509ContentType.Pfx/Pkcs12 and SerializedCert are not supported")]
	public virtual byte[] Export(X509ContentType contentType, string password)
	{
		byte[] password2 = ((password != null) ? Encoding.UTF8.GetBytes(password) : null);
		return Export(contentType, password2);
	}

	/// <summary>Exports the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object to a byte array using the specified format and a password.</summary>
	/// <returns>A byte array that represents the current <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object.</returns>
	/// <param name="contentType">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509ContentType" /> values that describes how to format the output data.</param>
	/// <param name="password">The password required to access the X.509 certificate data.</param>
	/// <exception cref="T:System.Security.Cryptography.CryptographicException">A value other than <see cref="F:System.Security.Cryptography.X509Certificates.X509ContentType.Cert" />, <see cref="F:System.Security.Cryptography.X509Certificates.X509ContentType.SerializedCert" />, or <see cref="F:System.Security.Cryptography.X509Certificates.X509ContentType.Pkcs12" /> was passed to the <paramref name="contentType" /> parameter.-or-The certificate could not be exported.</exception>
	[MonoTODO("X509ContentType.Pfx/Pkcs12 and SerializedCert are not supported. SecureString support is incomplete.")]
	public virtual byte[] Export(X509ContentType contentType, SecureString password)
	{
		byte[] password2 = password?.GetBuffer();
		return Export(contentType, password2);
	}

	internal byte[] Export(X509ContentType contentType, byte[] password)
	{
		if (x509 == null)
		{
			throw new CryptographicException(Locale.GetText("Certificate instance is empty."));
		}
		try
		{
			switch (contentType)
			{
			case X509ContentType.Cert:
				return x509.RawData;
			case X509ContentType.Pfx:
				throw new NotSupportedException();
			case X509ContentType.SerializedCert:
				throw new NotSupportedException();
			default:
			{
				string text = Locale.GetText("This certificate format '{0}' cannot be exported.", contentType);
				throw new CryptographicException(text);
			}
			}
		}
		finally
		{
			if (password != null)
			{
				Array.Clear(password, 0, password.Length);
			}
		}
	}

	/// <summary>Populates the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object with data from a byte array.</summary>
	/// <param name="rawData">A byte array containing data from an X.509 certificate. </param>
	/// <exception cref="T:System.ArgumentException">The <paramref name="rawData" /> parameter is null.-or-The length of the <paramref name="rawData" /> parameter is 0.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.KeyContainerPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Create" />
	/// </PermissionSet>
	[ComVisible(false)]
	public virtual void Import(byte[] rawData)
	{
		Import(rawData, (string)null, X509KeyStorageFlags.DefaultKeySet);
	}

	/// <summary>Populates the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object using data from a byte array, a password, and flags for determining how the private key is imported.</summary>
	/// <param name="rawData">A byte array containing data from an X.509 certificate. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <param name="keyStorageFlags">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509KeyStorageFlags" /> values that controls where and how the private key is imported. </param>
	/// <exception cref="T:System.ArgumentException">The <paramref name="rawData" /> parameter is null.-or-The length of the <paramref name="rawData" /> parameter is 0.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.KeyContainerPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Create" />
	/// </PermissionSet>
	[MonoTODO("missing KeyStorageFlags support")]
	[ComVisible(false)]
	public virtual void Import(byte[] rawData, string password, X509KeyStorageFlags keyStorageFlags)
	{
		Reset();
		if (password == null)
		{
			try
			{
				x509 = new Mono.Security.X509.X509Certificate(rawData);
				return;
			}
			catch (Exception inner)
			{
				try
				{
					PKCS12 pKCS = new PKCS12(rawData);
					if (pKCS.Certificates.Count > 0)
					{
						x509 = pKCS.Certificates[0];
					}
					else
					{
						x509 = null;
					}
					return;
				}
				catch
				{
					string text = Locale.GetText("Unable to decode certificate.");
					throw new CryptographicException(text, inner);
				}
			}
		}
		try
		{
			PKCS12 pKCS2 = new PKCS12(rawData, password);
			if (pKCS2.Certificates.Count > 0)
			{
				x509 = pKCS2.Certificates[0];
			}
			else
			{
				x509 = null;
			}
		}
		catch
		{
			x509 = new Mono.Security.X509.X509Certificate(rawData);
		}
	}

	/// <summary>Populates an <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object using data from a byte array, a password, and a key storage flag.</summary>
	/// <param name="rawData">A byte array that contains data from an X.509 certificate. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <param name="keyStorageFlags">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509KeyStorageFlags" /> values that controls where and how to import the private key. </param>
	/// <exception cref="T:System.ArgumentException">The <paramref name="rawData" /> parameter is null.-or-The length of the <paramref name="rawData" /> parameter is 0.</exception>
	[MonoTODO("SecureString support is incomplete")]
	public virtual void Import(byte[] rawData, SecureString password, X509KeyStorageFlags keyStorageFlags)
	{
		Import(rawData, (string)null, keyStorageFlags);
	}

	/// <summary>Populates the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object with information from a certificate file.</summary>
	/// <param name="fileName">The name of a certificate file represented as a string. </param>
	/// <exception cref="T:System.ArgumentException">The <paramref name="fileName" /> parameter is null.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.KeyContainerPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Create" />
	/// </PermissionSet>
	[ComVisible(false)]
	public virtual void Import(string fileName)
	{
		byte[] rawData = Load(fileName);
		Import(rawData, (string)null, X509KeyStorageFlags.DefaultKeySet);
	}

	/// <summary>Populates the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object with information from a certificate file, a password, and a <see cref="T:System.Security.Cryptography.X509Certificates.X509KeyStorageFlags" /> value.</summary>
	/// <param name="fileName">The name of a certificate file represented as a string. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <param name="keyStorageFlags">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509KeyStorageFlags" /> values that controls where and how the private key is imported. </param>
	/// <exception cref="T:System.ArgumentException">The <paramref name="fileName" /> parameter is null.</exception>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.FileIOPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Unrestricted="true" />
	///   <IPermission class="System.Security.Permissions.KeyContainerPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="Create" />
	/// </PermissionSet>
	[ComVisible(false)]
	[MonoTODO("missing KeyStorageFlags support")]
	public virtual void Import(string fileName, string password, X509KeyStorageFlags keyStorageFlags)
	{
		byte[] rawData = Load(fileName);
		Import(rawData, password, keyStorageFlags);
	}

	/// <summary>Populates an <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate" /> object with information from a certificate file, a password, and a key storage flag.</summary>
	/// <param name="fileName">The name of a certificate file. </param>
	/// <param name="password">The password required to access the X.509 certificate data. </param>
	/// <param name="keyStorageFlags">One of the <see cref="T:System.Security.Cryptography.X509Certificates.X509KeyStorageFlags" /> values that controls where and how to import the private key. </param>
	/// <exception cref="T:System.ArgumentException">The <paramref name="fileName" /> parameter is null.</exception>
	[MonoTODO("SecureString support is incomplete, missing KeyStorageFlags support")]
	public virtual void Import(string fileName, SecureString password, X509KeyStorageFlags keyStorageFlags)
	{
		byte[] rawData = Load(fileName);
		Import(rawData, (string)null, keyStorageFlags);
	}

	/// <summary>Resets the state of the <see cref="T:System.Security.Cryptography.X509Certificates.X509Certificate2" /> object.</summary>
	[ComVisible(false)]
	public virtual void Reset()
	{
		x509 = null;
		issuer_name = null;
		subject_name = null;
		hideDates = false;
		cachedCertificateHash = null;
	}
}
