using System.Collections;
using System.Collections.Generic;
using System.ComponentModel.Design;
using System.Globalization;
using System.Reflection;
using System.Runtime.CompilerServices;

namespace System.ComponentModel;

/// <summary>Provides information about the characteristics for a component, such as its attributes, properties, and events. This class cannot be inherited.</summary>
public sealed class TypeDescriptor
{
	private sealed class AttributeProvider : TypeDescriptionProvider
	{
		private sealed class AttributeTypeDescriptor : CustomTypeDescriptor
		{
			private Attribute[] attributes;

			public AttributeTypeDescriptor(ICustomTypeDescriptor parent, Attribute[] attributes)
				: base(parent)
			{
				this.attributes = attributes;
			}

			public override AttributeCollection GetAttributes()
			{
				AttributeCollection attributeCollection = base.GetAttributes();
				if (attributeCollection != null && attributeCollection.Count > 0)
				{
					return AttributeCollection.FromExisting(attributeCollection, attributes);
				}
				return new AttributeCollection(attributes);
			}
		}

		private Attribute[] attributes;

		public AttributeProvider(Attribute[] attributes, TypeDescriptionProvider parent)
			: base(parent)
		{
			this.attributes = attributes;
		}

		public override ICustomTypeDescriptor GetTypeDescriptor(Type type, object instance)
		{
			return new AttributeTypeDescriptor(base.GetTypeDescriptor(type, instance), attributes);
		}
	}

	private sealed class WrappedTypeDescriptionProvider : TypeDescriptionProvider
	{
		public TypeDescriptionProvider Wrapped { get; private set; }

		public WrappedTypeDescriptionProvider(TypeDescriptionProvider wrapped)
		{
			Wrapped = wrapped;
		}

		public override object CreateInstance(IServiceProvider provider, Type objectType, Type[] argTypes, object[] args)
		{
			TypeDescriptionProvider wrapped = Wrapped;
			if (wrapped == null)
			{
				return base.CreateInstance(provider, objectType, argTypes, args);
			}
			return wrapped.CreateInstance(provider, objectType, argTypes, args);
		}

		public override IDictionary GetCache(object instance)
		{
			TypeDescriptionProvider wrapped = Wrapped;
			if (wrapped == null)
			{
				return base.GetCache(instance);
			}
			return wrapped.GetCache(instance);
		}

		public override ICustomTypeDescriptor GetExtendedTypeDescriptor(object instance)
		{
			return new DefaultTypeDescriptor(this, null, instance);
		}

		public override string GetFullComponentName(object component)
		{
			TypeDescriptionProvider wrapped = Wrapped;
			if (wrapped == null)
			{
				return base.GetFullComponentName(component);
			}
			return wrapped.GetFullComponentName(component);
		}

		public override Type GetReflectionType(Type type, object instance)
		{
			TypeDescriptionProvider wrapped = Wrapped;
			if (wrapped == null)
			{
				return base.GetReflectionType(type, instance);
			}
			return wrapped.GetReflectionType(type, instance);
		}

		public override ICustomTypeDescriptor GetTypeDescriptor(Type objectType, object instance)
		{
			TypeDescriptionProvider wrapped = Wrapped;
			if (wrapped == null)
			{
				return new DefaultTypeDescriptor(this, objectType, instance);
			}
			return wrapped.GetTypeDescriptor(objectType, instance);
		}
	}

	private sealed class DefaultTypeDescriptor : CustomTypeDescriptor
	{
		private TypeDescriptionProvider owner;

		private Type objectType;

		private object instance;

		public DefaultTypeDescriptor(TypeDescriptionProvider owner, Type objectType, object instance)
		{
			this.owner = owner;
			this.objectType = objectType;
			this.instance = instance;
		}

		public override AttributeCollection GetAttributes()
		{
			if (owner is WrappedTypeDescriptionProvider wrappedTypeDescriptionProvider)
			{
				return wrappedTypeDescriptionProvider.Wrapped.GetTypeDescriptor(objectType, instance).GetAttributes();
			}
			if (instance != null)
			{
				return TypeDescriptor.GetAttributes(instance, false);
			}
			if (objectType != null)
			{
				return GetTypeInfo(objectType).GetAttributes();
			}
			return base.GetAttributes();
		}

		public override string GetClassName()
		{
			if (owner is WrappedTypeDescriptionProvider wrappedTypeDescriptionProvider)
			{
				return wrappedTypeDescriptionProvider.Wrapped.GetTypeDescriptor(objectType, instance).GetClassName();
			}
			return base.GetClassName();
		}

		public override PropertyDescriptor GetDefaultProperty()
		{
			if (owner is WrappedTypeDescriptionProvider wrappedTypeDescriptionProvider)
			{
				return wrappedTypeDescriptionProvider.Wrapped.GetTypeDescriptor(objectType, instance).GetDefaultProperty();
			}
			if (objectType != null)
			{
				return GetTypeInfo(objectType).GetDefaultProperty();
			}
			if (instance != null)
			{
				return GetTypeInfo(instance.GetType()).GetDefaultProperty();
			}
			return base.GetDefaultProperty();
		}

		public override PropertyDescriptorCollection GetProperties()
		{
			if (owner is WrappedTypeDescriptionProvider wrappedTypeDescriptionProvider)
			{
				return wrappedTypeDescriptionProvider.Wrapped.GetTypeDescriptor(objectType, instance).GetProperties();
			}
			if (instance != null)
			{
				return TypeDescriptor.GetProperties(instance, (Attribute[])null, false);
			}
			if (objectType != null)
			{
				return GetTypeInfo(objectType).GetProperties(null);
			}
			return base.GetProperties();
		}
	}

	private sealed class DefaultTypeDescriptionProvider : TypeDescriptionProvider
	{
		public override ICustomTypeDescriptor GetExtendedTypeDescriptor(object instance)
		{
			return new DefaultTypeDescriptor(this, null, instance);
		}

		public override ICustomTypeDescriptor GetTypeDescriptor(Type objectType, object instance)
		{
			return new DefaultTypeDescriptor(this, objectType, instance);
		}
	}

	private static readonly object creatingDefaultConverters;

	private static ArrayList defaultConverters;

	private static IComNativeDescriptorHandler descriptorHandler;

	private static Hashtable componentTable;

	private static Hashtable typeTable;

	private static Hashtable editors;

	private static object typeDescriptionProvidersLock;

	private static Dictionary<Type, LinkedList<TypeDescriptionProvider>> typeDescriptionProviders;

	private static object componentDescriptionProvidersLock;

	private static Dictionary<System.ComponentModel.WeakObjectWrapper, LinkedList<TypeDescriptionProvider>> componentDescriptionProviders;

	private static EventHandler onDispose;

	/// <summary>Gets the type of the Component Object Model (COM) object represented by the target component.</summary>
	/// <returns>The <see cref="T:System.Type" /> of the COM object represented by this component, or null for non-COM objects.</returns>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	[System.MonoNotSupported("Mono does not support COM")]
	public static Type ComObjectType
	{
		get
		{
			throw new NotImplementedException();
		}
	}

	private static ArrayList DefaultConverters
	{
		get
		{
			lock (creatingDefaultConverters)
			{
				if (defaultConverters != null)
				{
					return defaultConverters;
				}
				defaultConverters = new ArrayList();
				defaultConverters.Add(new DictionaryEntry(typeof(bool), typeof(BooleanConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(byte), typeof(ByteConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(sbyte), typeof(SByteConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(string), typeof(StringConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(char), typeof(CharConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(short), typeof(Int16Converter)));
				defaultConverters.Add(new DictionaryEntry(typeof(int), typeof(Int32Converter)));
				defaultConverters.Add(new DictionaryEntry(typeof(long), typeof(Int64Converter)));
				defaultConverters.Add(new DictionaryEntry(typeof(ushort), typeof(UInt16Converter)));
				defaultConverters.Add(new DictionaryEntry(typeof(uint), typeof(UInt32Converter)));
				defaultConverters.Add(new DictionaryEntry(typeof(ulong), typeof(UInt64Converter)));
				defaultConverters.Add(new DictionaryEntry(typeof(float), typeof(SingleConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(double), typeof(DoubleConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(decimal), typeof(DecimalConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(void), typeof(TypeConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(Array), typeof(ArrayConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(CultureInfo), typeof(CultureInfoConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(DateTime), typeof(DateTimeConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(Guid), typeof(GuidConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(TimeSpan), typeof(TimeSpanConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(ICollection), typeof(CollectionConverter)));
				defaultConverters.Add(new DictionaryEntry(typeof(Enum), typeof(EnumConverter)));
			}
			return defaultConverters;
		}
	}

	/// <summary>Gets or sets the provider for the Component Object Model (COM) type information for the target component.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.IComNativeDescriptorHandler" /> instance representing the COM type information provider.</returns>
	[Obsolete("Use ComObjectType")]
	public static IComNativeDescriptorHandler ComNativeDescriptorHandler
	{
		get
		{
			return descriptorHandler;
		}
		set
		{
			descriptorHandler = value;
		}
	}

	/// <summary>Occurs when the cache for a component is cleared.</summary>
	public static event RefreshEventHandler Refreshed;

	private TypeDescriptor()
	{
	}

	static TypeDescriptor()
	{
		creatingDefaultConverters = new object();
		componentTable = new Hashtable();
		typeTable = new Hashtable();
		typeDescriptionProvidersLock = new object();
		componentDescriptionProvidersLock = new object();
		typeDescriptionProviders = new Dictionary<Type, LinkedList<TypeDescriptionProvider>>();
		componentDescriptionProviders = new Dictionary<System.ComponentModel.WeakObjectWrapper, LinkedList<TypeDescriptionProvider>>(new System.ComponentModel.WeakObjectWrapperComparer());
	}

	/// <summary>Adds class-level attributes to the target component instance.</summary>
	/// <returns>The newly created <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> that was used to add the specified attributes.</returns>
	/// <param name="instance">An instance of the target component.</param>
	/// <param name="attributes">An array of <see cref="T:System.Attribute" /> objects to add to the component's class.</param>
	/// <exception cref="T:System.ArgumentNullException">One or both of the parameters is null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static TypeDescriptionProvider AddAttributes(object instance, params Attribute[] attributes)
	{
		if (instance == null)
		{
			throw new ArgumentNullException("instance");
		}
		if (attributes == null)
		{
			throw new ArgumentNullException("attributes");
		}
		AttributeProvider attributeProvider = new AttributeProvider(attributes, GetProvider(instance));
		AddProvider(attributeProvider, instance);
		return attributeProvider;
	}

	/// <summary>Adds class-level attributes to the target component type.</summary>
	/// <returns>The newly created <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> that was used to add the specified attributes.</returns>
	/// <param name="type">The <see cref="T:System.Type" /> of the target component.</param>
	/// <param name="attributes">An array of <see cref="T:System.Attribute" /> objects to add to the component's class.</param>
	/// <exception cref="T:System.ArgumentNullException">One or both of the parameters is null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static TypeDescriptionProvider AddAttributes(Type type, params Attribute[] attributes)
	{
		if (type == null)
		{
			throw new ArgumentNullException("type");
		}
		if (attributes == null)
		{
			throw new ArgumentNullException("attributes");
		}
		AttributeProvider attributeProvider = new AttributeProvider(attributes, GetProvider(type));
		AddProvider(attributeProvider, type);
		return attributeProvider;
	}

	/// <summary>Adds a type description provider for a single instance of a component.</summary>
	/// <param name="provider">The <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> to add.</param>
	/// <param name="instance">An instance of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">One or both of the parameters are null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static void AddProvider(TypeDescriptionProvider provider, object instance)
	{
		if (provider == null)
		{
			throw new ArgumentNullException("provider");
		}
		if (instance == null)
		{
			throw new ArgumentNullException("instance");
		}
		lock (componentDescriptionProvidersLock)
		{
			System.ComponentModel.WeakObjectWrapper key = new System.ComponentModel.WeakObjectWrapper(instance);
			if (!componentDescriptionProviders.TryGetValue(key, out var value))
			{
				value = new LinkedList<TypeDescriptionProvider>();
				componentDescriptionProviders.Add(new System.ComponentModel.WeakObjectWrapper(instance), value);
			}
			value.AddLast(provider);
			key = null;
			Refresh(instance);
		}
	}

	/// <summary>Adds a type description provider for a component class.</summary>
	/// <param name="provider">The <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> to add.</param>
	/// <param name="type">The <see cref="T:System.Type" /> of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">One or both of the parameters are null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static void AddProvider(TypeDescriptionProvider provider, Type type)
	{
		if (provider == null)
		{
			throw new ArgumentNullException("provider");
		}
		if (type == null)
		{
			throw new ArgumentNullException("type");
		}
		lock (typeDescriptionProvidersLock)
		{
			if (!typeDescriptionProviders.TryGetValue(type, out var value))
			{
				value = new LinkedList<TypeDescriptionProvider>();
				typeDescriptionProviders.Add(type, value);
			}
			value.AddLast(provider);
			Refresh(type);
		}
	}

	/// <summary>Creates an object that can substitute for another data type. </summary>
	/// <returns>An instance of the substitute data type if an associated <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> is found; otherwise, null.</returns>
	/// <param name="provider">The service provider that provides a <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> service. This parameter can be null.</param>
	/// <param name="objectType">The <see cref="T:System.Type" /> of object to create.</param>
	/// <param name="argTypes">An optional array of parameter types to be passed to the object's constructor. This parameter can be null or an array of zero length.</param>
	/// <param name="args">An optional array of parameter values to pass to the object's constructor. If not null, the number of elements must be the same as <paramref name="argTypes" />. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="objectType" /> is null, or <paramref name="args" /> is null when <paramref name="argTypes" /> is not null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="argTypes" /> and <paramref name="args" /> have different number of elements.</exception>
	[System.MonoTODO]
	public static object CreateInstance(IServiceProvider provider, Type objectType, Type[] argTypes, object[] args)
	{
		if (objectType == null)
		{
			throw new ArgumentNullException("objectType");
		}
		object obj = null;
		if (provider != null && provider.GetService(typeof(TypeDescriptionProvider)) is TypeDescriptionProvider typeDescriptionProvider)
		{
			obj = typeDescriptionProvider.CreateInstance(provider, objectType, argTypes, args);
		}
		if (obj == null)
		{
			obj = Activator.CreateInstance(objectType, args);
		}
		return obj;
	}

	/// <summary>Adds an editor table for the given editor base type. </summary>
	/// <param name="editorBaseType">The editor base type to add the editor table for. If a table already exists for this type, this method will do nothing. </param>
	/// <param name="table">The <see cref="T:System.Collections.Hashtable" /> to add. </param>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	internal static void AddEditorTable(Type editorBaseType, Hashtable table)
	{
		if (editorBaseType == null)
		{
			throw new ArgumentNullException("editorBaseType");
		}
		if (editors == null)
		{
			editors = new Hashtable();
		}
		if (!editors.ContainsKey(editorBaseType))
		{
			editors[editorBaseType] = table;
		}
	}

	/// <summary>Creates an instance of the designer associated with the specified component and of the specified type of designer.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.Design.IDesigner" /> that is an instance of the designer for the component, or null if no designer can be found.</returns>
	/// <param name="component">An <see cref="T:System.ComponentModel.IComponent" /> that specifies the component to associate with the designer. </param>
	/// <param name="designerBaseType">A <see cref="T:System.Type" /> that represents the type of designer to create. </param>
	public static IDesigner CreateDesigner(IComponent component, Type designerBaseType)
	{
		string assemblyQualifiedName = designerBaseType.AssemblyQualifiedName;
		AttributeCollection attributes = GetAttributes(component);
		foreach (Attribute item in attributes)
		{
			if (item is DesignerAttribute designerAttribute && assemblyQualifiedName == designerAttribute.DesignerBaseTypeName)
			{
				Type typeFromName = GetTypeFromName(component, designerAttribute.DesignerTypeName);
				if (typeFromName != null)
				{
					return (IDesigner)Activator.CreateInstance(typeFromName);
				}
			}
		}
		return null;
	}

	/// <summary>Creates a new event descriptor that is identical to an existing event descriptor by dynamically generating descriptor information from a specified event on a type.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptor" /> that is bound to a type.</returns>
	/// <param name="componentType">The type of the component the event lives on. </param>
	/// <param name="name">The name of the event. </param>
	/// <param name="type">The type of the delegate that handles the event. </param>
	/// <param name="attributes">The attributes for this event. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.ReflectionPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="TypeInformation, MemberAccess" />
	/// </PermissionSet>
	public static EventDescriptor CreateEvent(Type componentType, string name, Type type, params Attribute[] attributes)
	{
		return new System.ComponentModel.ReflectionEventDescriptor(componentType, name, type, attributes);
	}

	/// <summary>Creates a new event descriptor that is identical to an existing event descriptor, when passed the existing <see cref="T:System.ComponentModel.EventDescriptor" />.</summary>
	/// <returns>A new <see cref="T:System.ComponentModel.EventDescriptor" /> that has merged the specified metadata attributes with the existing metadata attributes.</returns>
	/// <param name="componentType">The type of the component for which to create the new event. </param>
	/// <param name="oldEventDescriptor">The existing event information. </param>
	/// <param name="attributes">The new attributes. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.ReflectionPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="TypeInformation, MemberAccess" />
	/// </PermissionSet>
	public static EventDescriptor CreateEvent(Type componentType, EventDescriptor oldEventDescriptor, params Attribute[] attributes)
	{
		return new System.ComponentModel.ReflectionEventDescriptor(componentType, oldEventDescriptor, attributes);
	}

	/// <summary>Creates and dynamically binds a property descriptor to a type, using the specified property name, type, and attribute array.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptor" /> that is bound to the specified type and that has the specified metadata attributes merged with the existing metadata attributes.</returns>
	/// <param name="componentType">The <see cref="T:System.Type" /> of the component that the property is a member of. </param>
	/// <param name="name">The name of the property. </param>
	/// <param name="type">The <see cref="T:System.Type" /> of the property. </param>
	/// <param name="attributes">The new attributes for this property. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.ReflectionPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="TypeInformation, MemberAccess" />
	/// </PermissionSet>
	public static PropertyDescriptor CreateProperty(Type componentType, string name, Type type, params Attribute[] attributes)
	{
		return new System.ComponentModel.ReflectionPropertyDescriptor(componentType, name, type, attributes);
	}

	/// <summary>Creates a new property descriptor from an existing property descriptor, using the specified existing <see cref="T:System.ComponentModel.PropertyDescriptor" /> and attribute array.</summary>
	/// <returns>A new <see cref="T:System.ComponentModel.PropertyDescriptor" /> that has the specified metadata attributes merged with the existing metadata attributes.</returns>
	/// <param name="componentType">The <see cref="T:System.Type" /> of the component that the property is a member of. </param>
	/// <param name="oldPropertyDescriptor">The existing property descriptor. </param>
	/// <param name="attributes">The new attributes for this property. </param>
	/// <PermissionSet>
	///   <IPermission class="System.Security.Permissions.ReflectionPermission, mscorlib, Version=2.0.3600.0, Culture=neutral, PublicKeyToken=b77a5c561934e089" version="1" Flags="TypeInformation, MemberAccess" />
	/// </PermissionSet>
	public static PropertyDescriptor CreateProperty(Type componentType, PropertyDescriptor oldPropertyDescriptor, params Attribute[] attributes)
	{
		return new System.ComponentModel.ReflectionPropertyDescriptor(componentType, oldPropertyDescriptor, attributes);
	}

	/// <summary>Returns a collection of attributes for the specified type of component.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.AttributeCollection" /> with the attributes for the type of the component. If the component is null, this method returns an empty collection.</returns>
	/// <param name="componentType">The <see cref="T:System.Type" /> of the target component. </param>
	public static AttributeCollection GetAttributes(Type componentType)
	{
		if (componentType == null)
		{
			return AttributeCollection.Empty;
		}
		return GetTypeInfo(componentType).GetAttributes();
	}

	/// <summary>Returns the collection of attributes for the specified component.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.AttributeCollection" /> containing the attributes for the component. If <paramref name="component" /> is null, this method returns an empty collection.</returns>
	/// <param name="component">The component for which you want to get attributes. </param>
	public static AttributeCollection GetAttributes(object component)
	{
		return GetAttributes(component, noCustomTypeDesc: false);
	}

	/// <summary>Returns a collection of attributes for the specified component and a Boolean indicating that a custom type descriptor has been created.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.AttributeCollection" /> with the attributes for the component. If the component is null, this method returns an empty collection.</returns>
	/// <param name="component">The component for which you want to get attributes. </param>
	/// <param name="noCustomTypeDesc">true to use a baseline set of attributes from the custom type descriptor if <paramref name="component" /> is of type <see cref="T:System.ComponentModel.ICustomTypeDescriptor" />; otherwise, false.</param>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static AttributeCollection GetAttributes(object component, bool noCustomTypeDesc)
	{
		if (component == null)
		{
			return AttributeCollection.Empty;
		}
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetAttributes();
		}
		if (component is IComponent { Site: not null } component2)
		{
			return GetComponentInfo(component2).GetAttributes();
		}
		return GetTypeInfo(component.GetType()).GetAttributes();
	}

	/// <summary>Returns the name of the class for the specified component using the default type descriptor.</summary>
	/// <returns>A <see cref="T:System.String" /> containing the name of the class for the specified component.</returns>
	/// <param name="component">The <see cref="T:System.Object" /> for which you want the class name. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	public static string GetClassName(object component)
	{
		return GetClassName(component, noCustomTypeDesc: false);
	}

	/// <summary>Returns the name of the class for the specified component using a custom type descriptor.</summary>
	/// <returns>A <see cref="T:System.String" /> containing the name of the class for the specified component.</returns>
	/// <param name="component">The <see cref="T:System.Object" /> for which you want the class name. </param>
	/// <param name="noCustomTypeDesc">true to consider custom type description information; otherwise, false.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static string GetClassName(object component, bool noCustomTypeDesc)
	{
		if (component == null)
		{
			throw new ArgumentNullException("component", "component cannot be null");
		}
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			string text = ((ICustomTypeDescriptor)component).GetClassName();
			if (text == null)
			{
				text = ((ICustomTypeDescriptor)component).GetComponentName();
			}
			if (text == null)
			{
				text = component.GetType().FullName;
			}
			return text;
		}
		return component.GetType().FullName;
	}

	/// <summary>Returns the name of the specified component using the default type descriptor.</summary>
	/// <returns>A <see cref="T:System.String" /> containing the name of the specified component, or null if there is no component name.</returns>
	/// <param name="component">The <see cref="T:System.Object" /> for which you want the class name. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static string GetComponentName(object component)
	{
		return GetComponentName(component, noCustomTypeDesc: false);
	}

	/// <summary>Returns the name of the specified component using a custom type descriptor.</summary>
	/// <returns>The name of the class for the specified component, or null if there is no component name.</returns>
	/// <param name="component">The <see cref="T:System.Object" /> for which you want the class name. </param>
	/// <param name="noCustomTypeDesc">true to consider custom type description information; otherwise, false.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static string GetComponentName(object component, bool noCustomTypeDesc)
	{
		if (component == null)
		{
			throw new ArgumentNullException("component", "component cannot be null");
		}
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetComponentName();
		}
		if (component is IComponent { Site: not null } component2)
		{
			return component2.Site.Name;
		}
		return null;
	}

	/// <summary>Returns the fully qualified name of the component.</summary>
	/// <returns>The fully qualified name of the specified component, or null if the component has no name.</returns>
	/// <param name="component">The <see cref="T:System.ComponentModel.Component" /> to find the name for.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null.</exception>
	[System.MonoNotSupported("")]
	public static string GetFullComponentName(object component)
	{
		throw new NotImplementedException();
	}

	/// <summary>Returns the name of the class for the specified type.</summary>
	/// <returns>A <see cref="T:System.String" /> containing the name of the class for the specified component type.</returns>
	/// <param name="componentType">The <see cref="T:System.Type" /> of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="componentType" /> is null.</exception>
	[System.MonoNotSupported("")]
	public static string GetClassName(Type componentType)
	{
		throw new NotImplementedException();
	}

	/// <summary>Returns a type converter for the type of the specified component.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.TypeConverter" /> for the specified component.</returns>
	/// <param name="component">A component to get the converter for. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static TypeConverter GetConverter(object component)
	{
		return GetConverter(component, noCustomTypeDesc: false);
	}

	/// <summary>Returns a type converter for the type of the specified component with a custom type descriptor.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.TypeConverter" /> for the specified component.</returns>
	/// <param name="component">A component to get the converter for. </param>
	/// <param name="noCustomTypeDesc">true to consider custom type description information; otherwise, false.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static TypeConverter GetConverter(object component, bool noCustomTypeDesc)
	{
		if (component == null)
		{
			throw new ArgumentNullException("component", "component cannot be null");
		}
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetConverter();
		}
		Type type = null;
		AttributeCollection attributes = GetAttributes(component, noCustomTypeDesc: false);
		TypeConverterAttribute typeConverterAttribute = (TypeConverterAttribute)attributes[typeof(TypeConverterAttribute)];
		if (typeConverterAttribute != null && typeConverterAttribute.ConverterTypeName.Length > 0)
		{
			type = GetTypeFromName(component as IComponent, typeConverterAttribute.ConverterTypeName);
		}
		if (type == null)
		{
			type = FindDefaultConverterType(component.GetType());
		}
		if (type != null)
		{
			ConstructorInfo constructor = type.GetConstructor(new Type[1] { typeof(Type) });
			if (constructor != null)
			{
				return (TypeConverter)constructor.Invoke(new object[1] { component.GetType() });
			}
			return (TypeConverter)Activator.CreateInstance(type);
		}
		return null;
	}

	/// <summary>Returns a type converter for the specified type.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.TypeConverter" /> for the specified type.</returns>
	/// <param name="type">The <see cref="T:System.Type" /> of the target component. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	public static TypeConverter GetConverter(Type type)
	{
		if (type == null)
		{
			throw new ArgumentNullException("type");
		}
		Type type2 = null;
		AttributeCollection attributes = GetAttributes(type);
		TypeConverterAttribute typeConverterAttribute = (TypeConverterAttribute)attributes[typeof(TypeConverterAttribute)];
		if (typeConverterAttribute != null && typeConverterAttribute.ConverterTypeName.Length > 0)
		{
			type2 = GetTypeFromName(null, typeConverterAttribute.ConverterTypeName);
		}
		if (type2 == null)
		{
			type2 = FindDefaultConverterType(type);
		}
		if (type2 != null)
		{
			ConstructorInfo constructor = type2.GetConstructor(new Type[1] { typeof(Type) });
			if (constructor != null)
			{
				return (TypeConverter)constructor.Invoke(new object[1] { type });
			}
			return (TypeConverter)Activator.CreateInstance(type2);
		}
		return null;
	}

	private static Type FindDefaultConverterType(Type type)
	{
		Type type2 = null;
		if (type != null)
		{
			if (type.IsGenericType && type.GetGenericTypeDefinition() == typeof(Nullable<>))
			{
				return typeof(NullableConverter);
			}
			foreach (DictionaryEntry defaultConverter in DefaultConverters)
			{
				if ((Type)defaultConverter.Key == type)
				{
					return (Type)defaultConverter.Value;
				}
			}
		}
		Type type3 = type;
		while (type3 != null && type3 != typeof(object))
		{
			foreach (DictionaryEntry defaultConverter2 in DefaultConverters)
			{
				Type type4 = (Type)defaultConverter2.Key;
				if (type4.IsAssignableFrom(type3))
				{
					type2 = (Type)defaultConverter2.Value;
					break;
				}
			}
			type3 = type3.BaseType;
		}
		if (type2 == null)
		{
			type2 = ((type == null || !type.IsInterface) ? typeof(TypeConverter) : typeof(ReferenceConverter));
		}
		return type2;
	}

	/// <summary>Returns the default event for the specified type of component.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptor" /> with the default event, or null if there are no events.</returns>
	/// <param name="componentType">The <see cref="T:System.Type" /> of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	public static EventDescriptor GetDefaultEvent(Type componentType)
	{
		return GetTypeInfo(componentType).GetDefaultEvent();
	}

	/// <summary>Returns the default event for the specified component.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptor" /> with the default event, or null if there are no events.</returns>
	/// <param name="component">The component to get the event for. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static EventDescriptor GetDefaultEvent(object component)
	{
		return GetDefaultEvent(component, noCustomTypeDesc: false);
	}

	/// <summary>Returns the default event for a component with a custom type descriptor.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptor" /> with the default event, or null if there are no events.</returns>
	/// <param name="component">The component to get the event for. </param>
	/// <param name="noCustomTypeDesc">true to consider custom type description information; otherwise, false.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static EventDescriptor GetDefaultEvent(object component, bool noCustomTypeDesc)
	{
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetDefaultEvent();
		}
		if (component is IComponent { Site: not null } component2)
		{
			return GetComponentInfo(component2).GetDefaultEvent();
		}
		return GetTypeInfo(component.GetType()).GetDefaultEvent();
	}

	/// <summary>Returns the default property for the specified type of component.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptor" /> with the default property, or null if there are no properties.</returns>
	/// <param name="componentType">A <see cref="T:System.Type" /> that represents the class to get the property for. </param>
	public static PropertyDescriptor GetDefaultProperty(Type componentType)
	{
		return GetTypeInfo(componentType).GetDefaultProperty();
	}

	/// <summary>Returns the default property for the specified component.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptor" /> with the default property, or null if there are no properties.</returns>
	/// <param name="component">The component to get the default property for. </param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static PropertyDescriptor GetDefaultProperty(object component)
	{
		return GetDefaultProperty(component, noCustomTypeDesc: false);
	}

	/// <summary>Returns the default property for the specified component with a custom type descriptor.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptor" /> with the default property, or null if there are no properties.</returns>
	/// <param name="component">The component to get the default property for. </param>
	/// <param name="noCustomTypeDesc">true to consider custom type description information; otherwise, false.</param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static PropertyDescriptor GetDefaultProperty(object component, bool noCustomTypeDesc)
	{
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetDefaultProperty();
		}
		if (component is IComponent { Site: not null } component2)
		{
			return GetComponentInfo(component2).GetDefaultProperty();
		}
		return GetTypeInfo(component.GetType()).GetDefaultProperty();
	}

	internal static object CreateEditor(Type t, Type componentType)
	{
		if (t == null)
		{
			return null;
		}
		try
		{
			return Activator.CreateInstance(t);
		}
		catch
		{
		}
		try
		{
			return Activator.CreateInstance(t, componentType);
		}
		catch
		{
		}
		return null;
	}

	private static object FindEditorInTable(Type componentType, Type editorBaseType, Hashtable table)
	{
		object obj = null;
		object obj2 = null;
		if (componentType == null || editorBaseType == null || table == null)
		{
			return null;
		}
		for (Type type = componentType; type != null; type = type.BaseType)
		{
			obj = table[type];
			if (obj != null)
			{
				break;
			}
		}
		if (obj == null)
		{
			Type[] interfaces = componentType.GetInterfaces();
			foreach (Type key in interfaces)
			{
				obj = table[key];
				if (obj != null)
				{
					break;
				}
			}
		}
		if (obj == null)
		{
			return null;
		}
		if (obj is string)
		{
			obj2 = CreateEditor(Type.GetType((string)obj), componentType);
		}
		else if (obj is Type)
		{
			obj2 = CreateEditor((Type)obj, componentType);
		}
		else if (obj.GetType().IsSubclassOf(editorBaseType))
		{
			obj2 = obj;
		}
		if (obj2 != null)
		{
			table[componentType] = obj2;
		}
		return obj2;
	}

	/// <summary>Returns an editor with the specified base type for the specified type.</summary>
	/// <returns>An instance of the editor object that can be cast to the given base type, or null if no editor of the requested type can be found.</returns>
	/// <param name="type">The <see cref="T:System.Type" /> of the target component.</param>
	/// <param name="editorBaseType">A <see cref="T:System.Type" /> that represents the base type of the editor you are trying to find. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="type" /> or <paramref name="editorBaseType" /> is null. </exception>
	public static object GetEditor(Type componentType, Type editorBaseType)
	{
		Type type = null;
		object obj = null;
		object[] customAttributes = componentType.GetCustomAttributes(typeof(EditorAttribute), inherit: true);
		if (customAttributes != null && customAttributes.Length != 0)
		{
			object[] array = customAttributes;
			for (int i = 0; i < array.Length; i++)
			{
				EditorAttribute editorAttribute = (EditorAttribute)array[i];
				type = GetTypeFromName(null, editorAttribute.EditorTypeName);
				if (type != null && type.IsSubclassOf(editorBaseType))
				{
					break;
				}
			}
		}
		if (type != null)
		{
			obj = CreateEditor(type, componentType);
		}
		if (type == null || obj == null)
		{
			RuntimeHelpers.RunClassConstructor(editorBaseType.TypeHandle);
			if (editors != null)
			{
				obj = FindEditorInTable(componentType, editorBaseType, editors[editorBaseType] as Hashtable);
			}
		}
		return obj;
	}

	/// <summary>Gets an editor with the specified base type for the specified component.</summary>
	/// <returns>An instance of the editor that can be cast to the specified editor type, or null if no editor of the requested type can be found.</returns>
	/// <param name="component">The component to get the editor for. </param>
	/// <param name="editorBaseType">A <see cref="T:System.Type" /> that represents the base type of the editor you want to find. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> or <paramref name="editorBaseType" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static object GetEditor(object component, Type editorBaseType)
	{
		return GetEditor(component, editorBaseType, noCustomTypeDesc: false);
	}

	/// <summary>Returns an editor with the specified base type and with a custom type descriptor for the specified component.</summary>
	/// <returns>An instance of the editor that can be cast to the specified editor type, or null if no editor of the requested type can be found.</returns>
	/// <param name="component">The component to get the editor for. </param>
	/// <param name="editorBaseType">A <see cref="T:System.Type" /> that represents the base type of the editor you want to find. </param>
	/// <param name="noCustomTypeDesc">A flag indicating whether custom type description information should be considered.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="component" /> or <paramref name="editorBaseType" /> is null. </exception>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static object GetEditor(object component, Type editorBaseType, bool noCustomTypeDesc)
	{
		if (component == null)
		{
			throw new ArgumentNullException("component");
		}
		if (editorBaseType == null)
		{
			throw new ArgumentNullException("editorBaseType");
		}
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetEditor(editorBaseType);
		}
		object[] customAttributes = component.GetType().GetCustomAttributes(typeof(EditorAttribute), inherit: true);
		if (customAttributes.Length == 0)
		{
			return null;
		}
		string assemblyQualifiedName = editorBaseType.AssemblyQualifiedName;
		object[] array = customAttributes;
		for (int i = 0; i < array.Length; i++)
		{
			EditorAttribute editorAttribute = (EditorAttribute)array[i];
			if (editorAttribute.EditorBaseTypeName == assemblyQualifiedName)
			{
				Type type = Type.GetType(editorAttribute.EditorTypeName, throwOnError: true);
				return Activator.CreateInstance(type);
			}
		}
		return null;
	}

	/// <summary>Returns the collection of events for the specified component.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptorCollection" /> with the events for this component.</returns>
	/// <param name="component">A component to get the events for. </param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static EventDescriptorCollection GetEvents(object component)
	{
		return GetEvents(component, noCustomTypeDesc: false);
	}

	/// <summary>Returns the collection of events for a specified type of component.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptorCollection" /> with the events for this component.</returns>
	/// <param name="componentType">The <see cref="T:System.Type" /> of the target component.</param>
	public static EventDescriptorCollection GetEvents(Type componentType)
	{
		return GetEvents(componentType, null);
	}

	/// <summary>Returns the collection of events for a specified component using a specified array of attributes as a filter.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptorCollection" /> with the events that match the specified attributes for this component.</returns>
	/// <param name="component">A component to get the events for. </param>
	/// <param name="attributes">An array of type <see cref="T:System.Attribute" /> that you can use as a filter. </param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static EventDescriptorCollection GetEvents(object component, Attribute[] attributes)
	{
		return GetEvents(component, attributes, noCustomTypeDesc: false);
	}

	/// <summary>Returns the collection of events for a specified component with a custom type descriptor.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptorCollection" /> with the events for this component.</returns>
	/// <param name="component">A component to get the events for. </param>
	/// <param name="noCustomTypeDesc">true to consider custom type description information; otherwise, false.</param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static EventDescriptorCollection GetEvents(object component, bool noCustomTypeDesc)
	{
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetEvents();
		}
		if (component is IComponent { Site: not null } component2)
		{
			return GetComponentInfo(component2).GetEvents();
		}
		return GetTypeInfo(component.GetType()).GetEvents();
	}

	/// <summary>Returns the collection of events for a specified type of component using a specified array of attributes as a filter.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptorCollection" /> with the events that match the specified attributes for this component.</returns>
	/// <param name="componentType">The <see cref="T:System.Type" /> of the target component.</param>
	/// <param name="attributes">An array of type <see cref="T:System.Attribute" /> that you can use as a filter. </param>
	public static EventDescriptorCollection GetEvents(Type componentType, Attribute[] attributes)
	{
		return GetTypeInfo(componentType).GetEvents(attributes);
	}

	/// <summary>Returns the collection of events for a specified component using a specified array of attributes as a filter and using a custom type descriptor.</summary>
	/// <returns>An <see cref="T:System.ComponentModel.EventDescriptorCollection" /> with the events that match the specified attributes for this component.</returns>
	/// <param name="component">A component to get the events for. </param>
	/// <param name="attributes">An array of type <see cref="T:System.Attribute" /> to use as a filter. </param>
	/// <param name="noCustomTypeDesc">true to consider custom type description information; otherwise, false.</param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static EventDescriptorCollection GetEvents(object component, Attribute[] attributes, bool noCustomTypeDesc)
	{
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetEvents(attributes);
		}
		if (component is IComponent { Site: not null } component2)
		{
			return GetComponentInfo(component2).GetEvents(attributes);
		}
		return GetTypeInfo(component.GetType()).GetEvents(attributes);
	}

	/// <summary>Returns the collection of properties for a specified component.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptorCollection" /> with the properties for the specified component.</returns>
	/// <param name="component">A component to get the properties for. </param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static PropertyDescriptorCollection GetProperties(object component)
	{
		return GetProperties(component, noCustomTypeDesc: false);
	}

	/// <summary>Returns the collection of properties for a specified type of component.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptorCollection" /> with the properties for a specified type of component.</returns>
	/// <param name="componentType">A <see cref="T:System.Type" /> that represents the component to get properties for.</param>
	public static PropertyDescriptorCollection GetProperties(Type componentType)
	{
		return GetProperties(componentType, null);
	}

	/// <summary>Returns the collection of properties for a specified component using a specified array of attributes as a filter.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptorCollection" /> with the properties that match the specified attributes for the specified component.</returns>
	/// <param name="component">A component to get the properties for. </param>
	/// <param name="attributes">An array of type <see cref="T:System.Attribute" /> to use as a filter. </param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static PropertyDescriptorCollection GetProperties(object component, Attribute[] attributes)
	{
		return GetProperties(component, attributes, noCustomTypeDesc: false);
	}

	/// <summary>Returns the collection of properties for a specified component using a specified array of attributes as a filter and using a custom type descriptor.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptorCollection" /> with the events that match the specified attributes for the specified component.</returns>
	/// <param name="component">A component to get the properties for. </param>
	/// <param name="attributes">An array of type <see cref="T:System.Attribute" /> to use as a filter. </param>
	/// <param name="noCustomTypeDesc">true to not consider custom type description information; otherwise, false.</param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	public static PropertyDescriptorCollection GetProperties(object component, Attribute[] attributes, bool noCustomTypeDesc)
	{
		if (component == null)
		{
			return PropertyDescriptorCollection.Empty;
		}
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetProperties(attributes);
		}
		if (component is IComponent { Site: not null } component2)
		{
			return GetComponentInfo(component2).GetProperties(attributes);
		}
		return GetTypeInfo(component.GetType()).GetProperties(attributes);
	}

	/// <summary>Returns the collection of properties for a specified component using the default type descriptor.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptorCollection" /> with the properties for a specified component.</returns>
	/// <param name="component">A component to get the properties for. </param>
	/// <param name="noCustomTypeDesc">true to not consider custom type description information; otherwise, false.</param>
	/// <exception cref="T:System.NotSupportedException">
	///   <paramref name="component" /> is a cross-process remoted object.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static PropertyDescriptorCollection GetProperties(object component, bool noCustomTypeDesc)
	{
		if (component == null)
		{
			return PropertyDescriptorCollection.Empty;
		}
		if (!noCustomTypeDesc && component is ICustomTypeDescriptor)
		{
			return ((ICustomTypeDescriptor)component).GetProperties();
		}
		if (component is IComponent { Site: not null } component2)
		{
			return GetComponentInfo(component2).GetProperties();
		}
		return GetTypeInfo(component.GetType()).GetProperties();
	}

	/// <summary>Returns the collection of properties for a specified type of component using a specified array of attributes as a filter.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.PropertyDescriptorCollection" /> with the properties that match the specified attributes for this type of component.</returns>
	/// <param name="componentType">The <see cref="T:System.Type" /> of the target component.</param>
	/// <param name="attributes">An array of type <see cref="T:System.Attribute" /> to use as a filter. </param>
	public static PropertyDescriptorCollection GetProperties(Type componentType, Attribute[] attributes)
	{
		return GetTypeInfo(componentType).GetProperties(attributes);
	}

	/// <summary>Returns the type description provider for the specified component.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> associated with the specified component.</returns>
	/// <param name="instance">An instance of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="instance" /> is null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static TypeDescriptionProvider GetProvider(object instance)
	{
		if (instance == null)
		{
			throw new ArgumentNullException("instance");
		}
		TypeDescriptionProvider typeDescriptionProvider = null;
		lock (componentDescriptionProvidersLock)
		{
			System.ComponentModel.WeakObjectWrapper key = new System.ComponentModel.WeakObjectWrapper(instance);
			if (componentDescriptionProviders.TryGetValue(key, out var value) && value.Count > 0)
			{
				typeDescriptionProvider = value.Last.Value;
			}
			key = null;
		}
		if (typeDescriptionProvider == null)
		{
			typeDescriptionProvider = GetProvider(instance.GetType());
		}
		if (typeDescriptionProvider == null)
		{
			return new DefaultTypeDescriptionProvider();
		}
		return new WrappedTypeDescriptionProvider(typeDescriptionProvider);
	}

	/// <summary>Returns the type description provider for the specified type.</summary>
	/// <returns>A <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> associated with the specified type.</returns>
	/// <param name="type">The <see cref="T:System.Type" /> of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="type" /> is null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static TypeDescriptionProvider GetProvider(Type type)
	{
		if (type == null)
		{
			throw new ArgumentNullException("type");
		}
		TypeDescriptionProvider typeDescriptionProvider = null;
		lock (typeDescriptionProvidersLock)
		{
			LinkedList<TypeDescriptionProvider> value;
			while (!typeDescriptionProviders.TryGetValue(type, out value))
			{
				value = null;
				type = type.BaseType;
				if (type == null)
				{
					break;
				}
			}
			if (value != null && value.Count > 0)
			{
				typeDescriptionProvider = value.Last.Value;
			}
		}
		if (typeDescriptionProvider == null)
		{
			return new DefaultTypeDescriptionProvider();
		}
		return new WrappedTypeDescriptionProvider(typeDescriptionProvider);
	}

	/// <summary>Returns a <see cref="T:System.Type" /> that can be used to perform reflection, given an object.</summary>
	/// <returns>A <see cref="T:System.Type" /> for the specified object.</returns>
	/// <param name="instance">An instance of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="instance" /> is null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static Type GetReflectionType(object instance)
	{
		if (instance == null)
		{
			throw new ArgumentNullException("instance");
		}
		return instance.GetType();
	}

	/// <summary>Returns a <see cref="T:System.Type" /> that can be used to perform reflection, given a class type.</summary>
	/// <returns>A <see cref="T:System.Type" /> of the specified class.</returns>
	/// <param name="type">The <see cref="T:System.Type" /> of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="type" /> is null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static Type GetReflectionType(Type type)
	{
		if (type == null)
		{
			throw new ArgumentNullException("type");
		}
		return type;
	}

	/// <summary>Creates a primary-secondary association between two objects.</summary>
	/// <param name="primary">The primary <see cref="T:System.Object" />.</param>
	/// <param name="secondary">The secondary <see cref="T:System.Object" />.</param>
	/// <exception cref="T:System.ArgumentNullException">One or both of the parameters are null.</exception>
	/// <exception cref="T:System.ArgumentException">
	///   <paramref name="primary" /> is equal to <paramref name="secondary" />.</exception>
	[System.MonoNotSupported("Associations not supported")]
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static void CreateAssociation(object primary, object secondary)
	{
		throw new NotImplementedException();
	}

	/// <summary>Returns an instance of the type associated with the specified primary object.</summary>
	/// <returns>An instance of the secondary type that has been associated with the primary object if an association exists; otherwise, <paramref name="primary" /> if no specified association exists.</returns>
	/// <param name="type">The <see cref="T:System.Type" /> of the target component.</param>
	/// <param name="primary">The primary object of the association.</param>
	/// <exception cref="T:System.ArgumentNullException">One or both of the parameters are null.</exception>
	[System.MonoNotSupported("Associations not supported")]
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static object GetAssociation(Type type, object primary)
	{
		throw new NotImplementedException();
	}

	/// <summary>Removes an association between two objects.</summary>
	/// <param name="primary">The primary <see cref="T:System.Object" />.</param>
	/// <param name="secondary">The secondary <see cref="T:System.Object" />.</param>
	/// <exception cref="T:System.ArgumentNullException">One or both of the parameters are null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	[System.MonoNotSupported("Associations not supported")]
	public static void RemoveAssociation(object primary, object secondary)
	{
		throw new NotImplementedException();
	}

	/// <summary>Removes all associations for a primary object.</summary>
	/// <param name="primary">The primary <see cref="T:System.Object" /> in an association.</param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="primary" /> is null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	[System.MonoNotSupported("Associations not supported")]
	public static void RemoveAssociations(object primary)
	{
		throw new NotImplementedException();
	}

	/// <summary>Removes a previously added type description provider that is associated with the specified object.</summary>
	/// <param name="provider">The <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> to remove.</param>
	/// <param name="instance">An instance of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">One or both of the parameters are null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static void RemoveProvider(TypeDescriptionProvider provider, object instance)
	{
		if (provider == null)
		{
			throw new ArgumentNullException("provider");
		}
		if (instance == null)
		{
			throw new ArgumentNullException("instance");
		}
		lock (componentDescriptionProvidersLock)
		{
			System.ComponentModel.WeakObjectWrapper key = new System.ComponentModel.WeakObjectWrapper(instance);
			if (componentDescriptionProviders.TryGetValue(key, out var value) && value.Count > 0)
			{
				RemoveProvider(provider, value);
			}
			key = null;
		}
		Refreshed?.Invoke(new RefreshEventArgs(instance));
	}

	/// <summary>Removes a previously added type description provider that is associated with the specified type.</summary>
	/// <param name="provider">The <see cref="T:System.ComponentModel.TypeDescriptionProvider" /> to remove.</param>
	/// <param name="type">The <see cref="T:System.Type" /> of the target component.</param>
	/// <exception cref="T:System.ArgumentNullException">One or both of the parameters are null.</exception>
	[EditorBrowsable(EditorBrowsableState.Advanced)]
	public static void RemoveProvider(TypeDescriptionProvider provider, Type type)
	{
		if (provider == null)
		{
			throw new ArgumentNullException("provider");
		}
		if (type == null)
		{
			throw new ArgumentNullException("type");
		}
		lock (typeDescriptionProvidersLock)
		{
			if (typeDescriptionProviders.TryGetValue(type, out var value) && value.Count > 0)
			{
				RemoveProvider(provider, value);
			}
		}
		Refreshed?.Invoke(new RefreshEventArgs(type));
	}

	private static void RemoveProvider(TypeDescriptionProvider provider, LinkedList<TypeDescriptionProvider> plist)
	{
		LinkedListNode<TypeDescriptionProvider> linkedListNode = plist.Last;
		LinkedListNode<TypeDescriptionProvider> first = plist.First;
		while (true)
		{
			TypeDescriptionProvider value = linkedListNode.Value;
			if (value == provider)
			{
				plist.Remove(linkedListNode);
				break;
			}
			if (linkedListNode == first)
			{
				break;
			}
			linkedListNode = linkedListNode.Previous;
		}
	}

	/// <summary>Sorts descriptors using the name of the descriptor.</summary>
	/// <param name="infos">An <see cref="T:System.Collections.IList" /> that contains the descriptors to sort. </param>
	/// <exception cref="T:System.ArgumentNullException">
	///   <paramref name="infos" /> is null.</exception>
	public static void SortDescriptorArray(IList infos)
	{
		string[] array = new string[infos.Count];
		object[] array2 = new object[infos.Count];
		for (int i = 0; i < array.Length; i++)
		{
			array[i] = ((MemberDescriptor)infos[i]).Name;
			array2[i] = infos[i];
		}
		Array.Sort(array, array2);
		infos.Clear();
		object[] array3 = array2;
		foreach (object value in array3)
		{
			infos.Add(value);
		}
	}

	/// <summary>Clears the properties and events for the specified assembly from the cache.</summary>
	/// <param name="assembly">The <see cref="T:System.Reflection.Assembly" /> that represents the assembly to refresh. Each <see cref="T:System.Type" /> in this assembly will be refreshed. </param>
	public static void Refresh(Assembly assembly)
	{
		Type[] types = assembly.GetTypes();
		foreach (Type type in types)
		{
			Refresh(type);
		}
	}

	/// <summary>Clears the properties and events for the specified module from the cache.</summary>
	/// <param name="module">The <see cref="T:System.Reflection.Module" /> that represents the module to refresh. Each <see cref="T:System.Type" /> in this module will be refreshed. </param>
	public static void Refresh(Module module)
	{
		Type[] types = module.GetTypes();
		foreach (Type type in types)
		{
			Refresh(type);
		}
	}

	/// <summary>Clears the properties and events for the specified component from the cache.</summary>
	/// <param name="component">A component for which the properties or events have changed. </param>
	public static void Refresh(object component)
	{
		lock (componentTable)
		{
			componentTable.Remove(component);
		}
		if (Refreshed != null)
		{
			Refreshed(new RefreshEventArgs(component));
		}
	}

	/// <summary>Clears the properties and events for the specified type of component from the cache.</summary>
	/// <param name="type">The <see cref="T:System.Type" /> of the target component.</param>
	public static void Refresh(Type type)
	{
		lock (typeTable)
		{
			typeTable.Remove(type);
		}
		if (Refreshed != null)
		{
			Refreshed(new RefreshEventArgs(type));
		}
	}

	private static void OnComponentDisposed(object sender, EventArgs args)
	{
		lock (componentTable)
		{
			componentTable.Remove(sender);
		}
	}

	internal static System.ComponentModel.ComponentInfo GetComponentInfo(IComponent com)
	{
		lock (componentTable)
		{
			System.ComponentModel.ComponentInfo componentInfo = (System.ComponentModel.ComponentInfo)componentTable[com];
			if (componentInfo == null)
			{
				if (onDispose == null)
				{
					onDispose = OnComponentDisposed;
				}
				com.Disposed += onDispose;
				componentInfo = new System.ComponentModel.ComponentInfo(com);
				componentTable[com] = componentInfo;
			}
			return componentInfo;
		}
	}

	internal static System.ComponentModel.TypeInfo GetTypeInfo(Type type)
	{
		lock (typeTable)
		{
			System.ComponentModel.TypeInfo typeInfo = (System.ComponentModel.TypeInfo)typeTable[type];
			if (typeInfo == null)
			{
				typeInfo = new System.ComponentModel.TypeInfo(type);
				typeTable[type] = typeInfo;
			}
			return typeInfo;
		}
	}

	private static Type GetTypeFromName(IComponent component, string typeName)
	{
		Type type = null;
		if (component != null && component.Site != null)
		{
			ITypeResolutionService typeResolutionService = (ITypeResolutionService)component.Site.GetService(typeof(ITypeResolutionService));
			if (typeResolutionService != null)
			{
				type = typeResolutionService.GetType(typeName);
			}
		}
		if (type == null)
		{
			type = Type.GetType(typeName);
		}
		return type;
	}
}
