Shader "Colr/Master Shader" {
	Properties {
		_TopColor ("Top Color", Vector) = (0,1,0,0)
		_BottomColor ("Bottom Color", Vector) = (0,0.5,0.5,0)
		_FrontTopColor ("Front Top Color", Vector) = (1,0,0,0)
		_FrontBottomColor ("Front Bottom Color", Vector) = (1,0,0,0)
		_BackTopColor ("Back Top Color", Vector) = (0.5,0.5,0,0)
		_BackBottomColor ("Back Bottom Color", Vector) = (0.5,0.5,0,0)
		_RightTopColor ("Right Top Color", Vector) = (0,0,1,0)
		_RightBottomColor ("Right Bottom Color", Vector) = (0,0,1,0)
		_LeftTopColor ("Left Top Color", Vector) = (0.5,0,0.5,0)
		_LeftBottomColor ("Left Bottom Color", Vector) = (0.5,0,0.5,0)
		_GradientYStartPos ("Gradient start Y", Float) = 0
		_GradientHeight ("Gradient Height", Float) = 10
		_LightTint ("Light Color", Vector) = (1,1,1,0)
		_AmbientColor ("Ambient Color", Vector) = (0.5,0.5,0.5,0)
		_AmbientPower ("Ambient Power", Range(0, 2)) = 0
		_LightmapColor ("Lightmap Color", Vector) = (0,0,0,0)
		_LightmapPower ("Lightmap Power", Range(0, 5)) = 0.5
	}
	//DummyShaderTextExporter
	SubShader{
		Tags { "RenderType" = "Opaque" }
		LOD 200

		Pass
		{
			HLSLPROGRAM
			#pragma vertex vert
			#pragma fragment frag

			float4x4 unity_ObjectToWorld;
			float4x4 unity_MatrixVP;

			struct Vertex_Stage_Input
			{
				float4 pos : POSITION;
			};

			struct Vertex_Stage_Output
			{
				float4 pos : SV_POSITION;
			};

			Vertex_Stage_Output vert(Vertex_Stage_Input input)
			{
				Vertex_Stage_Output output;
				output.pos = mul(unity_MatrixVP, mul(unity_ObjectToWorld, input.pos));
				return output;
			}

			float4 frag(Vertex_Stage_Output input) : SV_TARGET
			{
				return float4(1.0, 1.0, 1.0, 1.0); // RGBA
			}

			ENDHLSL
		}
	}
	Fallback "VertexLit"
	//CustomEditor "MasterShaderEditor"
}